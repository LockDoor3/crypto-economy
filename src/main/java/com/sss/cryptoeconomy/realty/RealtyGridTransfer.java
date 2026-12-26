package com.sss.cryptoeconomy.realty;

import java.io.*;
import java.util.*;
import java.util.zip.*;
import net.minecraft.nbt.*;
import net.minecraft.world.level.block.state.BlockState;

/** Only the visible block grid leaves the client. Never transports or opens a user-supplied path,
 * entity data, tile NBT, ticks, inventory contents or command data. */
final class RealtyGridTransfer {
    static final int CHUNK=24*1024, MAX_BYTES=32*1024*1024;
    private static final long MAX_DECODED_BYTES=256L<<20;
    static final int MAX_SESSIONS=4;
    // One active worker plus four queued jobs can temporarily outlive replaced sessions.
    private static final int MEMORY_SLOTS=MAX_SESSIONS+5;
    private static final int MAGIC_V1=0x52475931, MAGIC_V2=0x52475932;
    static int limit(RealtyLimits limits){return limit(limits,Runtime.getRuntime().maxMemory());}
    static int limit(RealtyLimits limits,long heapMax){return (int)Math.min(limits.compressedBytes(),Math.min(MAX_BYTES,heapMax/(8*MEMORY_SLOTS)));}
    static int cellLimit(RealtyLimits l){return cellLimit(l,Runtime.getRuntime().maxMemory());}
    static int cellLimit(RealtyLimits l,long heapMax){
        // Count active sessions plus queued decoder work even after session replacement;
        // budget 16 bytes per canonical cell from one-quarter heap; separate scan/world memory checks still apply.
        long cells=Math.min(Math.min(l.decodedBytes(),MAX_DECODED_BYTES)/16,heapMax/(4L*MEMORY_SLOTS*16));
        return (int)Math.min(l.schemeCells(),cells);
    }
    static byte[] encode(LitematicReader.Blueprint source,RealtyLimits limits) throws IOException {
        int n=Math.addExact(Math.addExact(source.cells().size(),source.airPositions().size()),source.protectedCells().size());
        boolean protectedFormat=!source.protectedCells().isEmpty();
        if(n<1||n>cellLimit(limits))throw new IOException("Schematic exceeds multiplayer import limit");
        var palette=new LinkedHashMap<Object,Integer>();
        long[] rows=new long[n];int at=0;
        for(var c:source.cells()){
            int k=palette.computeIfAbsent(c.state(),s->palette.size()+1);
            if(k>65535)throw new IOException("Schematic palette too large");
            rows[at++]=(LitematicReader.wirePosition(c.pos())<<16)|k;
        }
        for(var p:source.airPositions())rows[at++]=LitematicReader.wirePosition(p)<<16;
        for(var c:source.protectedCells()){int k=palette.computeIfAbsent(c.state(),v->palette.size()+1);if(k>65535)throw new IOException("Schematic palette too large");rows[at++]=(LitematicReader.wirePosition(c.pos())<<16)|k;}
        Arrays.sort(rows);
        var bytes=new ByteArrayOutputStream();final int cap=limit(limits);
        var bounded=new OutputStream(){
            public void write(int v)throws IOException{if(bytes.size()>=cap)throw new IOException("Transfer too large");bytes.write(v);}
            public void write(byte[] b,int o,int l)throws IOException{if(l>cap-bytes.size())throw new IOException("Transfer too large");bytes.write(b,o,l);}
        };
        try(var out=new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(bounded)))){
            out.writeInt(protectedFormat?MAGIC_V2:MAGIC_V1);out.writeInt(n);out.writeInt(palette.size());
            for(var value:palette.keySet()){
                if(protectedFormat){boolean protectedId=value instanceof net.minecraft.resources.ResourceLocation;out.writeBoolean(protectedId);if(protectedId){writeText(out,value.toString());continue;}}
                var tag=NbtUtils.writeBlockState((BlockState)value);writeText(out,tag.getString("Name"));var props=tag.getCompound("Properties");
                out.writeByte(props.size());for(var k:props.getAllKeys()){writeText(out,k);writeText(out,props.getString(k));}
            }
            for(long row:rows)out.writeLong(row);
        }
        return bytes.toByteArray();
    }
    private static void writeText(DataOutput out,String s)throws IOException{
        var bytes=s.getBytes(java.nio.charset.StandardCharsets.UTF_8);if(bytes.length<1||bytes.length>255)throw new IOException("Invalid state token");
        out.writeByte(bytes.length);out.write(bytes);
    }
    private static String text(DataInput in)throws IOException{
        int n=in.readUnsignedByte();if(n==0)throw new IOException("Empty state token");
        byte[] b=new byte[n];in.readFully(b);return new String(b,java.nio.charset.StandardCharsets.UTF_8);
    }
    static LitematicReader.Blueprint decode(byte[] raw,String title,RealtyLimits limits)throws IOException {
        if(raw.length<1||raw.length>limit(limits))throw new IOException("Invalid transfer length");
        try(var gz=new GZIPInputStream(new ByteArrayInputStream(raw))){
            var bounded=new FilterInputStream(gz){
                long left=Math.min(limits.decodedBytes(),MAX_DECODED_BYTES);
                public int read(byte[] b,int off,int len)throws IOException{if(left<=0)throw new IOException("Decoded limit");int n=super.read(b,off,(int)Math.min(left,len));if(n>0)left-=n;return n;}
                public int read()throws IOException{if(left<=0)throw new IOException("Decoded limit");int n=super.read();if(n>=0)left--;return n;}
            };
            var in=new DataInputStream(new BufferedInputStream(bounded));int magic=in.readInt();if(magic!=MAGIC_V1&&magic!=MAGIC_V2)throw new IOException("Invalid format");boolean protectedFormat=magic==MAGIC_V2;
            int n=in.readInt(),count=in.readInt();if(n<1||n>cellLimit(limits)||count<1||count>Math.min(n,65535))throw new IOException("Invalid grid dimensions");
            var states=new BlockState[count];var missing=new net.minecraft.resources.ResourceLocation[count];
            for(int i=0;i<count;i++){
                if(protectedFormat&&in.readBoolean()){var id=net.minecraft.resources.ResourceLocation.tryParse(text(in));if(id==null||id.getPath().isEmpty())throw new IOException("Invalid protected block ID");missing[i]=id;continue;}
                var tag=new CompoundTag();tag.putString("Name",text(in));int keys=in.readUnsignedByte();if(keys>32)throw new IOException("State properties");
                var props=new CompoundTag();
                for(int j=0;j<keys;j++){String k=text(in);if(props.contains(k))throw new IOException("Duplicate state property");props.putString(k,text(in));}
                if(keys>0)tag.put("Properties",props);
                try { states[i]=LitematicReader.blockState(tag); }
                catch(LitematicReader.UnknownBlock unavailable){missing[i]=unavailable.id;continue;}
                // Only stable, sanitized placement states survive, never container contents or active redstone.
                states[i]=LitematicReader.emptyContainerState(LitematicReader.inactiveRedstoneState(states[i]));
            }
            return LitematicReader.fromWire(in,RealtyBuild.cleanName(title),states,missing,n);
        }
    }
}
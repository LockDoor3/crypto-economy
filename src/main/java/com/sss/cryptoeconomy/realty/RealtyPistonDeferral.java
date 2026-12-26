package com.sss.cryptoeconomy.realty;

import java.io.*;
import java.nio.file.*;
import java.nio.channels.FileChannel;
import java.util.*;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.CheckedOutputStream;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Own only pistons that a new Realty order actually installed. The small sidecar permits
 * cancellation of a native movement while the (potentially large) paid plan loads asynchronously.
 * Pending rechecks survive completion, cancellation, restart and unloaded chunks; they never ticket terrain. */
final class RealtyPistonDeferral {
    private static final int MAGIC=0x52505732, WAL_MAGIC=0x5250574a, BATCH=128;
    private static final long FILE_LIMIT=128L<<20;
    private static final org.slf4j.Logger LOG=LogUtils.getLogger();
    private record Key(String dimension,long position){}
    private final Path file,wal;
    private UUID request,lastReleased,journalRequest;
    private record Intent(UUID order,Key key,String before,byte code){}
    private Intent intent;
    private Map<Key,Byte> active=new HashMap<>();
    private LinkedHashMap<Key,Byte> pending=new LinkedHashMap<>();
    private boolean healthy=true,activeDirty,pendingDirty;
    private int nextWork,nextSave;
    RealtyPistonDeferral(Path manifest) {
        file=manifest.resolveSibling("crypto_economy-realty-pistons.dat");
        wal=manifest.resolveSibling("crypto_economy-realty-pistons.wal");
        if(Files.exists(file))try{
            long length=Files.size(file);
            if(length<22||length>FILE_LIMIT||length>Runtime.getRuntime().maxMemory()/8)throw new IOException("Invalid piston deferral size");
            var crc=new CRC32();
            try(var in=new DataInputStream(new CheckedInputStream(new BufferedInputStream(Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)),crc))){
                if(in.readInt()!=MAGIC)throw new IOException("Invalid piston deferral format");
                if(in.readBoolean())request=new UUID(in.readLong(),in.readLong());
                if(in.readBoolean())lastReleased=new UUID(in.readLong(),in.readLong());
                read(in,active,length);read(in,pending,length);
                long checksum=crc.getValue();
                if((request==null)!=active.isEmpty()||in.readLong()!=checksum||in.read()!=-1)throw new IOException("Invalid piston deferral body");
            }
        }catch(IOException|RuntimeException failure){
            healthy=false;request=null;active.clear();pending.clear();
            LOG.error("Cannot load Realty piston deferral; preserved its file",failure);
        }
        // Every newly placed piston has a forced PREPARE/CONFIRM proof before the server may
        // continue. Replaying a valid active-order journal does not infer ownership by world state.
        try{replay();}
        catch(IOException|RuntimeException failure){
            healthy=false;request=null;active.clear();intent=null;
            LOG.error("Cannot verify Realty piston ownership journal; construction must stop",failure);
        }
    }
    private static void read(DataInputStream in,Map<Key,Byte> target,long length)throws IOException{
        int groups=in.readInt();if(groups<0||groups>length/7)throw new IOException("Invalid piston dimension count");
        var dims=new HashSet<String>();
        for(int i=0;i<groups;i++){
            String dimension=in.readUTF();int count=in.readInt();
            if(dimension.length()>255||!dims.add(dimension)||ResourceLocation.tryParse(dimension)==null
                    ||count<=0||count>length/9||((long)count+target.size())>Runtime.getRuntime().maxMemory()/96)
                throw new IOException("Invalid piston deferral entries");
            for(int j=0;j<count;j++){
                long pos=in.readLong();byte code=in.readByte();
                if(code<1||code>12||target.put(new Key(dimension,pos),code)!=null)throw new IOException("Invalid piston position");
            }
        }
    }
    private static void write(DataOutputStream out,Map<Key,Byte> entries)throws IOException{
        var groups=new TreeMap<String,List<Map.Entry<Key,Byte>>>();
        for(var e:entries.entrySet())groups.computeIfAbsent(e.getKey().dimension(),x->new ArrayList<>()).add(e);
        out.writeInt(groups.size());
        for(var e:groups.entrySet()){
            out.writeUTF(e.getKey());out.writeInt(e.getValue().size());
            for(var row:e.getValue()){out.writeLong(row.getKey().position());out.writeByte(row.getValue());}
        }
    }
    private void save(UUID activeRequest,UUID released,Map<Key,Byte> held,Map<Key,Byte> wakes)throws IOException{
        if(!healthy)throw new IOException("Piston deferral storage unavailable");
        Files.createDirectories(file.getParent());Path tmp=Files.createTempFile(file.getParent(),"realty-pistons-",".tmp");
        try{
            var crc=new CRC32();
            try(var out=new DataOutputStream(new BufferedOutputStream(new CheckedOutputStream(Files.newOutputStream(tmp),crc)))){
                out.writeInt(MAGIC);out.writeBoolean(activeRequest!=null);
                if(activeRequest!=null){out.writeLong(activeRequest.getMostSignificantBits());out.writeLong(activeRequest.getLeastSignificantBits());}
                out.writeBoolean(released!=null);
                if(released!=null){out.writeLong(released.getMostSignificantBits());out.writeLong(released.getLeastSignificantBits());}
                write(out,held);write(out,wakes);out.flush();out.writeLong(crc.getValue());
            }
            if(Files.size(tmp)>FILE_LIMIT)throw new IOException("Piston deferral checkpoint too large");
            try(var channel=FileChannel.open(tmp,StandardOpenOption.WRITE)){channel.force(true);}
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(tmp);}
    }
    static byte code(BlockState s){
        int kind=s.is(Blocks.PISTON)?0:s.is(Blocks.STICKY_PISTON)?6:-1;
        return kind<0?0:(byte)(1+kind+s.getValue(BlockStateProperties.FACING).get3DDataValue());
    }
    static boolean newPiston(BlockState before,BlockState after){return code(before)==0&&code(after)!=0;}
    private static Key key(ServerLevel level,BlockPos pos){return new Key(level.dimension().location().toString(),pos.asLong());}
    boolean ready(UUID order){return healthy&&intent==null&&(request==null||request.equals(order))
            &&(journalRequest==null||journalRequest.equals(order));}
    /** A marked paid job always has a forced journal header, even before its first piston.
     * Absence cannot be mistaken for an empty new journal; only a terminal release may lack the WAL. */
    boolean canContinue(UUID order){return canContinue(order,false);}
    boolean canContinue(UUID order,boolean terminal){
        return ready(order)&&(order.equals(journalRequest)||terminal&&order.equals(lastReleased));
    }
    boolean beginOrder(UUID order){
        if(!healthy||intent!=null)return false;
        try{
            // The caller has no admitted job: only an empty abandoned header can be superseded.
            if(journalRequest!=null&&!journalRequest.equals(order)){
                if(!active.isEmpty())return false;
                release(journalRequest);
            }
            if(!ready(order)||order.equals(lastReleased))return false;
            ensureJournal(order);return true;
        }catch(IOException|RuntimeException failure){fail(failure);return false;}
    }
    boolean discardUnfunded(UUID order)throws IOException{
        if(order.equals(request)||intent!=null&&order.equals(intent.order()))return false;
        if(healthy&&order.equals(journalRequest))release(order); // only an empty header
        return true;
    }
    UUID activeRequest(){return request;}
    boolean hasTracked(){return !active.isEmpty()||!pending.isEmpty();}
    private static void key(DataOutputStream out,Key k)throws IOException{out.writeUTF(k.dimension());out.writeLong(k.position());}
    private static Key key(DataInputStream in)throws IOException{
        String dim=in.readUTF();long pos=in.readLong();
        if(dim.length()>255||ResourceLocation.tryParse(dim)==null)throw new IOException("Invalid piston journal dimension");
        return new Key(dim,pos);
    }
    @FunctionalInterface private interface Payload{void write(DataOutputStream out)throws IOException;}
    private void ensureJournal(UUID order)throws IOException{
        if(journalRequest!=null){if(!journalRequest.equals(order))throw new IOException("Another piston journal is active");return;}
        Files.createDirectories(wal.getParent());Path create=Files.createTempFile(wal.getParent(),"realty-piston-intent-",".tmp");
        try{
            try(var out=new DataOutputStream(Files.newOutputStream(create))){
                out.writeInt(WAL_MAGIC);out.writeLong(order.getMostSignificantBits());out.writeLong(order.getLeastSignificantBits());
            }
            try(var ch=FileChannel.open(create,StandardOpenOption.WRITE)){ch.force(true);}
            Files.move(create,wal,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);journalRequest=order;
        }finally{Files.deleteIfExists(create);}
    }
    private void append(int kind,Payload payload)throws IOException{
        if(!healthy||journalRequest==null)throw new IOException("Piston ownership journal unavailable");
        var bytes=new ByteArrayOutputStream();try(var data=new DataOutputStream(bytes)){data.writeByte(kind);payload.write(data);}
        byte[] record=bytes.toByteArray();if(record.length>8192)throw new IOException("Oversized piston placement proof");
        var crc=new CRC32();crc.update(record);
        try(var out=new RandomAccessFile(wal.toFile(),"rw")){
            long end=out.length();if(end+record.length+8>FILE_LIMIT)throw new IOException("Piston placement proof budget exceeded");
            try{out.seek(end);out.writeInt(record.length);out.write(record);out.writeInt((int)crc.getValue());out.getFD().sync();}
            catch(IOException failure){
                try{out.setLength(end);out.getFD().sync();}catch(IOException rollback){failure.addSuppressed(rollback);}
                throw failure;
            }
        }
    }
    private void replay()throws IOException{
        if(!Files.exists(wal))return;
        long len=Files.size(wal);if(len<20||len>FILE_LIMIT)throw new IOException("Invalid piston journal size");
        try(var in=new DataInputStream(new BufferedInputStream(Files.newInputStream(wal,LinkOption.NOFOLLOW_LINKS)))){
            if(in.readInt()!=WAL_MAGIC)throw new IOException("Invalid piston journal");
            UUID order=new UUID(in.readLong(),in.readLong());
            if(order.equals(lastReleased))return; // terminal snapshot was forced before deleting its WAL
            if(request!=null&&!request.equals(order))throw new IOException("Wrong active piston order");
            journalRequest=order;long consumed=20;
            while(consumed<len){
                int n=in.readInt();if(n<1||n>8192||consumed+8L+n>len)throw new IOException("Incomplete piston journal record");
                byte[] bytes=in.readNBytes(n);if(bytes.length!=n)throw new EOFException();
                var crc=new CRC32();crc.update(bytes);
                if(in.readInt()!=(int)crc.getValue())throw new IOException("Piston journal checksum mismatch");
                consumed+=8L+n;
                try(var row=new DataInputStream(new ByteArrayInputStream(bytes))){
                    switch(row.readUnsignedByte()){
                        case 1 -> {if(intent!=null)throw new IOException("Overlapping piston intents");
                            var k=key(row);byte code=row.readByte();String before=row.readUTF();
                            if(code<1||code>12||before.length()>4096)throw new IOException("Invalid piston intent");
                            intent=new Intent(order,k,before,code);}
                        case 2 -> {if(intent==null)throw new IOException("Missing piston intent");
                            confirmInMemory(intent);intent=null;}
                        case 3 -> {if(intent==null)throw new IOException("Missing abandoned intent");intent=null;}
                        case 4 -> forgetRaw(key(row));
                        default -> throw new IOException("Invalid piston journal operation");
                    }
                    if(row.read()!=-1)throw new IOException("Invalid trailing piston proof");
                }
            }
        }
    }
    /** Forced before native setBlock. An interrupted mutation may never claim a coincidentally
     * matching piston as ours: the unconfirmed intent instead stops this order. */
    boolean prepare(UUID order,ServerLevel level,BlockPos pos,BlockState before,BlockState target){
        if(!newPiston(before,target)||!ready(order))return false;
        try{
            ensureJournal(order);var k=key(level,pos);byte code=code(target);String prior=NbtUtils.writeBlockState(before).toString();
            append(1,out->{key(out,k);out.writeByte(code);out.writeUTF(prior);});
            intent=new Intent(order,k,prior,code);return true;
        }catch(IOException|RuntimeException failure){fail(failure);return false;}
    }
    private void confirmInMemory(Intent i){
        request=i.order();active.put(i.key(),i.code());activeDirty=true;
        if(pending.remove(i.key())!=null)pendingDirty=true;
    }
    /** Confirm only a real successful placement (not a matched block or recovered item receipt).
     * The append is forced before the next server step. Its active ownership can be recovered
     * even if the construction cursor has not reached the next durable checkpoint. */
    boolean placed(UUID order,ServerLevel level,BlockPos pos,BlockState before,BlockState target,BlockState observed){
        if(intent==null||!order.equals(intent.order())||!key(level,pos).equals(intent.key())
                ||!newPiston(before,target)||code(target)!=code(observed)||observed.getValue(BlockStateProperties.EXTENDED)){
            fail(new IOException("Piston placement proof did not match"));return false;
        }
        confirmInMemory(intent); // hold known actual placement even if the following force fails
        try{append(2,out->{});intent=null;return true;}
        catch(IOException|RuntimeException failure){fail(failure);return false;}
    }
    private void fail(Exception failure){
        healthy=false;LOG.error("Realty piston recovery stopped construction; journal preserved",failure);
    }
    private void resolveIntent(MinecraftServer server){
        if(!healthy||intent==null)return;
        var level=server.getLevel(ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse(intent.key().dimension())));
        var pos=BlockPos.of(intent.key().position());
        if(level==null||RealtyChunkReadiness.loadedChunk(level,pos)==null)return;
        // Only the exact original pre-mutation state proves a retry has no unverified piston.
        // An identical target state alone cannot establish that we, rather than a player, placed it.
        if(!NbtUtils.writeBlockState(level.getBlockState(pos)).toString().equals(intent.before()))return;
        try{append(3,out->{});intent=null;}
        catch(IOException failure){fail(failure);}
    }
    boolean holds(ServerLevel level,BlockPos pos,BlockState actual){
        if(request==null)return false;
        var k=key(level,pos);Byte wanted=active.get(k);
        if(wanted==null)return false;
        if(code(actual)!=wanted){forget(level,pos);return false;}
        return true;
    }
    /** An ordinary owner edit or outside piston move relinquishes the position rather than
     * attempting to protect/reclaim an unrelated block. Persist revocation before reuse. */
    void forget(ServerLevel level,BlockPos pos){
        var k=key(level,pos);
        if(active.containsKey(k)&&healthy){
            try{append(4,out->key(out,k));}catch(IOException failure){fail(failure);}
        }
        forgetRaw(k);
    }
    private void forgetRaw(Key k){
        if(active.remove(k)!=null){activeDirty=true;if(active.isEmpty())request=null;}
        if(pending.remove(k)!=null)pendingDirty=true;
    }
    void checkpoint()throws IOException{
        if(!activeDirty&&!pendingDirty)return;
        save(request,lastReleased,active,pending);activeDirty=pendingDirty=false;
    }
    /** Durably switch from inhibition to idempotent native rechecks BEFORE deleting a terminal order. */
    void release(UUID order)throws IOException{
        if(!healthy||intent!=null)throw new IOException("Unverified piston placement");
        if(!order.equals(request)&&!order.equals(journalRequest))return;
        var merged=new LinkedHashMap<Key,Byte>(pending);merged.putAll(active);
        save(null,order,Map.of(),merged);pending=merged;active.clear();request=null;lastReleased=order;journalRequest=null;
        activeDirty=pendingDirty=false;
        // A crash before deletion is safe: the released UUID is part of the forced snapshot.
        Files.deleteIfExists(wal);
    }
    void observe(ServerLevel level,BlockPos pos){
        if(!hasTracked())return;
        var k=key(level,pos);Byte wanted=active.get(k);if(wanted==null)wanted=pending.get(k);
        if(wanted!=null&&code(level.getBlockState(pos))!=wanted)forget(level,pos);
    }
    private static boolean neighborhoodLoaded(ServerLevel level,BlockPos p){
        // Vanilla signal checks and a twelve-block push may read beyond the piston chunk.
        for(int x=-16;x<=16;x+=16)for(int z=-16;z<=16;z+=16)
            if(RealtyChunkReadiness.loadedChunk(level,p.offset(x,0,z))==null)return false;
        return true;
    }
    void tick(MinecraftServer server,UUID owner,boolean recovered){
        if(!healthy)return;
        try{
            if(recovered){
                resolveIntent(server);
                if(intent==null&&journalRequest!=null&&!journalRequest.equals(owner))release(journalRequest);
                else if(intent==null&&request!=null&&!request.equals(owner))release(request);
            }
            int now=server.getTickCount();
            if(now-nextWork>=0){
                nextWork=now+5;
                int count=Math.min(BATCH,pending.size());
                for(int i=0;i<count;i++){
                    var row=pending.entrySet().iterator().next();var k=row.getKey();byte wanted=row.getValue();
                    pending.remove(k);
                    try{
                        var level=server.getLevel(ResourceKey.create(Registries.DIMENSION,ResourceLocation.parse(k.dimension())));
                        var pos=BlockPos.of(k.position());
                        if(level==null||!neighborhoodLoaded(level,pos)){pending.put(k,wanted);continue;}
                        var state=level.getBlockState(pos);
                        if(code(state)==wanted&& !holds(level,pos,state))
                            state.handleNeighborChanged(level,pos,state.getBlock(),pos,false);
                        pendingDirty=true;
                    }catch(RuntimeException failure){pending.put(k,wanted);LOG.debug("Realty piston recheck will retry",failure);}
                }
            }
            // Replaying an ordinary power recheck after a crash is idempotent. Batch queue
            // removals, but never checkpoint a new active placement ahead of its world save.
            if(now-nextSave>=0&&!activeDirty&&pendingDirty){nextSave=now+100;checkpoint();}
        }catch(IOException|RuntimeException failure){LOG.debug("Realty piston deferral storage waiting for recovery",failure);}
    }
    void flushPending(){
        if(!activeDirty&&pendingDirty)try{checkpoint();}catch(IOException failure){LOG.warn("Cannot save Realty piston rechecks",failure);}
    }
}

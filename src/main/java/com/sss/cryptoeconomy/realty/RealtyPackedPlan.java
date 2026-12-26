package com.sss.cryptoeconomy.realty;

import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.CheckedOutputStream;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.level.block.state.BlockState;

/** Immutable coordinates + dictionary of frozen terms. Positions never allocate a retained Java object. */
final class RealtyPackedPlan extends AbstractList<RealtyBuild.Step> implements RandomAccess {
    static final int THRESHOLD = 4096;
    private static final int MAGIC = 0x52504C31, MAX_KINDS = 131_072;
    private static final long DEFAULT_FILE_LIMIT = 64L << 20;
    private static final int LEGACY_FILE_STEPS = 2_500_000;
    private static final int STEP_BYTES = Long.BYTES + Integer.BYTES;
    // Keep the original file budget for default/legacy plans; raised cell limits add just the
    // fixed-width step records, not an unbounded allowance for the state dictionary.
    static long fileLimit(int steps) {
        if (steps < 1 || steps > RealtyBuild.MAX_BLOCKS) throw new IllegalArgumentException("Invalid realty plan size");
        return DEFAULT_FILE_LIMIT + (long)STEP_BYTES * Math.max(0, steps - LEGACY_FILE_STEPS);
    }
    // Recovery may load accepted work after the heap was reduced. Keep original checkpoint intact instead of allocating beyond budget.
    static boolean recoveryFitsHeap(int steps, long heapMax) {
        return steps>0 && steps<=Math.max(LEGACY_FILE_STEPS,heapMax/4/32);
    }
    private final long[] positions;
    private final int[] ids;
    private final List<Kind> kinds = new ArrayList<>();
    private Map<Kind,Integer> index = new HashMap<>();
    private int count;
    private boolean frozen;
    private record Kind(BlockState before, BlockState after, long cost, long fee) {}
    RealtyPackedPlan(int size) {
        if(size < 1 || size > RealtyBuild.MAX_BLOCKS) throw new IllegalArgumentException("Invalid realty plan size");
        positions = new long[size]; ids = new int[size];
    }
    void setStep(int i, BlockPos pos, BlockState before, BlockState after, long cost, long fee) {
        if(frozen || i!=count || i>=size()) throw new IllegalStateException("Plan requires sequential initialization");
        Kind kind = new Kind(before,after,cost,fee);
        Integer key = index.get(kind);
        if(key==null) {
            key = kinds.size();
            if(key>=MAX_KINDS) throw new IllegalArgumentException("Too many distinct realty step terms");
            index.put(kind,key); kinds.add(kind);
        }
        positions[i] = pos.asLong(); ids[i] = key; count++;
    }
    static RealtyPackedPlan fromSorted(List<RealtyBuild.Step> steps) {
        if(steps instanceof RealtyPackedPlan packed) return packed.freeze();
        var out = new RealtyPackedPlan(steps.size());
        for(var s:steps) out.setStep(out.count,s.pos(),s.before(),s.after(),s.cost(),s.breakFee());
        return out.freeze();
    }
    RealtyPackedPlan freeze(){
        if(count!=size()) throw new IllegalStateException("Incomplete realty plan");
        frozen = true; index = null; return this;
    }
    /** Material/status checks need only the dictionary entry, never a reconstructed Step and BlockPos. */
    BlockState afterAt(int i) {
        Objects.checkIndex(i,count);
        return kinds.get(ids[i]).after;
    }
    long positionAt(int i) { Objects.checkIndex(i,count);return positions[i]; }
    boolean hasPistons() { return kinds.stream().anyMatch(k->RealtyPistonDeferral.code(k.after)!=0); }
    boolean hasAttachments() { return kinds.stream().anyMatch(k->RealtyAttachmentSupport.direction(k.after)!=null||RealtyFirePlacement.fire(k.after)); }
    void indexRemovedBeds(it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap into){
        if(kinds.stream().noneMatch(k->RealtyContainerRemoval.bed(k.before)))return;
        var isBed=new boolean[kinds.size()];for(int i=0;i<isBed.length;i++)isBed[i]=RealtyContainerRemoval.bed(kinds.get(i).before);
        for(int i=0;i<size();i++)if(isBed[ids[i]])into.put(positions[i],i);
    }
    @Override public RealtyBuild.Step get(int i) {
        Objects.checkIndex(i,count);
        Kind k = kinds.get(ids[i]);
        return new RealtyBuild.Step(BlockPos.of(positions[i]),k.before,k.after,k.cost,k.fee);
    }
    @Override public int size(){ return ids.length; }

    /** Prefix aggregation by dictionary, used only at acceptance/recovery, never from a UI tick. */
    record Totals(int clears, long costs, long fees) {}
    Totals aggregate(int end, RealtyOrderMaterials.Accumulator materials, long labor, boolean paid) {
        return aggregate(end,materials,labor,paid,RealtyResearchQueue.EMPTY);
    }
    Totals aggregate(int end, RealtyOrderMaterials.Accumulator materials,long labor,boolean paid,RealtyResearchQueue research){
        return aggregate(end,materials,labor,paid,research,null);
    }
    Totals aggregate(int end, RealtyOrderMaterials.Accumulator materials,long labor,boolean paid,RealtyResearchQueue research,java.util.BitSet unbilled){
        return aggregate(end,materials,labor,paid,research,unbilled,null);
    }
    Totals aggregate(int end,RealtyOrderMaterials.Accumulator materials,long labor,boolean paid,RealtyResearchQueue research,
                     java.util.BitSet unbilled,RealtyDependencyOrder dependencies){
        if(!frozen || end<0 || end>size() || (unbilled!=null&&unbilled.length()>end)) throw new IllegalArgumentException("Invalid realty plan prefix");
        int[] counts = new int[kinds.size()];
        if(dependencies==null||dependencies.unchanged()){
            research.countPrefix(end,ids,counts);
            if(unbilled!=null)for(int i=unbilled.nextSetBit(0);i>=0;i=unbilled.nextSetBit(i+1))
                counts[ids[research.physicalIndex(i)]]--;
        }else for(int i=0;i<end;i++)
            if(unbilled==null||!unbilled.get(i))counts[ids[research.physicalIndex(dependencies.slot(i))]]++;
        long costs=0, fees=0; int clears=0;
        for(int i=0;i<counts.length;i++) if(counts[i]!=0) {
            Kind k=kinds.get(i); int n=counts[i];
            costs=Math.addExact(costs, Math.multiplyExact(k.cost,n));
            fees=Math.addExact(fees, Math.multiplyExact(k.fee,n));
            if(k.after.isAir()) clears+=n;
            else if(materials!=null) materials.batch(k.after,k.cost,labor,k.fee,n,paid);
        }
        return new Totals(clears,costs,fees);
    }
    private static void writeState(DataOutputStream out,BlockState s) throws IOException {
        String value=NbtUtils.writeBlockState(s).toString();
        if(value.length()>4096) throw new IOException("Realty state too large");
        out.writeUTF(value);
    }
    private static BlockState readState(DataInputStream in) throws IOException {
        String text=in.readUTF(); if(text.length()>4096) throw new IOException("Realty state too large");
        try {
            var tag=TagParser.parseTag(text);
            var state=NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(),tag);
            if(!NbtUtils.writeBlockState(state).equals(tag)) throw new IOException("Unavailable realty block state");
            return state;
        } catch(CommandSyntaxException e){ throw new IOException("Invalid realty block state",e); }
    }
    // Only the preparatory worker and its completion/cancel callback own this short-lived staging file.
    private Path prepared;
    private UUID preparedFor;
    /** Call on the background plan worker, never while a Minecraft world object is being read. */
    synchronized void prepare(Path worldRoot,UUID request) throws IOException {
        if(prepared!=null) throw new IOException("Realty plan already prepared");
        Path staged=Files.createTempFile(worldRoot,"crypto_economy-realty-staged-",".tmp");
        try {write(staged,request);prepared=staged;preparedFor=request;}
        finally {if(prepared==null) Files.deleteIfExists(staged);}
    }
    synchronized void discardPrepared() throws IOException {
        if(prepared!=null){Files.deleteIfExists(prepared);prepared=null;preparedFor=null;}
    }
    synchronized void publish(Path path,UUID request) throws IOException {
        if(prepared==null){write(path,request);return;}
        if(!request.equals(preparedFor)||!prepared.toAbsolutePath().normalize().getParent().equals(path.toAbsolutePath().normalize().getParent()))
            throw new IOException("Realty prepared plan mismatches world or request");
        Files.move(prepared,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        prepared=null; preparedFor=null;
    }
    /** The immutable file is forced and atomically published before its tiny progress manifest or any payment. */
    void write(Path file, UUID request) throws IOException {
        freeze();
        Path tmp=Files.createTempFile(file.getParent(),"realty-plan-",".tmp");
        try {
            var crc=new CRC32();
            try(var out=new DataOutputStream(new BufferedOutputStream(new CheckedOutputStream(Files.newOutputStream(tmp),crc),131072))) {
                out.writeInt(MAGIC); out.writeLong(request.getMostSignificantBits()); out.writeLong(request.getLeastSignificantBits());
                out.writeInt(size()); out.writeInt(kinds.size());
                var states=new IdentityHashMap<BlockState,Integer>();
                for(Kind k:kinds){states.computeIfAbsent(k.before,s->states.size()); states.computeIfAbsent(k.after,s->states.size());}
                var byId=new BlockState[states.size()]; states.forEach((s,id)->byId[id]=s);
                long sizeLimit=fileLimit(size());
                long tableLimit=sizeLimit-(long)STEP_BYTES*size()-24L*kinds.size()-Long.BYTES;
                out.writeInt(byId.length);
                for(var s:byId) {
                    writeState(out,s);
                    if(out.size()>tableLimit) throw new RealtyBuild.CheckpointTooLarge();
                }
                for(Kind k:kinds){out.writeInt(states.get(k.before));out.writeInt(states.get(k.after));out.writeLong(k.cost);out.writeLong(k.fee);}
                for(int i=0;i<size();i++){out.writeLong(positions[i]);out.writeInt(ids[i]);}
                out.flush(); out.writeLong(crc.getValue());
            }
            if(Files.size(tmp)>fileLimit(size())) throw new RealtyBuild.CheckpointTooLarge();
            try(var channel=FileChannel.open(tmp,StandardOpenOption.WRITE)){channel.force(true);}
            Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally {Files.deleteIfExists(tmp);}
    }

    static RealtyPackedPlan read(Path file, UUID request, RealtyPlacementRange range, boolean full, long labor) throws IOException {
        if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||range==null)
            throw new IOException("Missing or invalid realty plan");
        long length=Files.size(file);
        if(length>fileLimit(RealtyBuild.MAX_BLOCKS)) throw new IOException("Oversize realty plan");
        var crc=new CRC32();
        try(var in=new DataInputStream(new CheckedInputStream(new BufferedInputStream(Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS),131072),crc))) {
            if(in.readInt()!=MAGIC||in.readLong()!=request.getMostSignificantBits()||in.readLong()!=request.getLeastSignificantBits())
                throw new IOException("Wrong realty plan");
            int n=in.readInt(), k=in.readInt(), states=in.readInt();
            if(n<=0||n>RealtyBuild.MAX_BLOCKS||k<=0||k>n||k>MAX_KINDS||states<=0||states>(long)k*2 ||
                length>fileLimit(n)||length<40L+(long)STEP_BYTES*n+24L*k) throw new IOException("Invalid realty plan dimensions");
            if (!recoveryFitsHeap(n,Runtime.getRuntime().maxMemory())) throw new IOException("Insufficient heap for saved realty plan; checkpoint retained");
            var out=new RealtyPackedPlan(n); var table=new BlockState[states]; out.index=null;
            for(int i=0;i<states;i++)table[i]=readState(in);
            for(int i=0;i<k;i++){
                int a=in.readInt(), b=in.readInt();long price=in.readLong(), fee=in.readLong();
                if(a<0||b<0||a>=states||b>=states||!RealtyBuild.validSavedTerms(table[a],table[b],price,fee,full)
                        || (!table[b].isAir()&&labor>0&&price-fee<labor)) throw new IOException("Invalid realty price/state");
                out.kinds.add(new Kind(table[a],table[b],price,fee));
            }
            var seen=new RealtyPlacementRange.Seen(); var center=range.center();
            byte[] slab=new byte[12*8192]; var slabView=java.nio.ByteBuffer.wrap(slab);
            for(int i=0;i<n;i++) {
                if(i%8192==0){in.readFully(slab,0,12*Math.min(8192,n-i));slabView.position(0);}
                long position=slabView.getLong(); int id=slabView.getInt(); var p=BlockPos.of(position);
                if(id<0||id>=k||!range.contains(p)) throw new IOException("Invalid realty step");
                int key=RealtyPlacementRange.relativeKey(p,center);
                if(!seen.add(key)) throw new IOException("Duplicate realty step");
                out.positions[i]=position; out.ids[i]=id;
            }
            long actual=crc.getValue();
            if(in.readLong()!=actual||in.read()!=-1) throw new IOException("Realty plan checksum or length mismatch");
            out.count=n;return out.freeze();
        }
    }
}

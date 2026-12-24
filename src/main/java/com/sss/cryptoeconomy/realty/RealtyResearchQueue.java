package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.PortNbt;

import java.util.*;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

/** The original plan file never changes. Initially unstudied block types own contiguous runs
 * at its tail. New research releases whole runs after the already-authorized prefix. */
final class RealtyResearchQueue {
    record Run(Block block,int from,int end,int release){}
    static final RealtyResearchQueue EMPTY=new RealtyResearchQueue(List.of());
    final List<Run> physical;
    private final List<Run> order;
    private final int[] ends;
    private final int start;
    private final int epoch;
    private final boolean identity;

    private RealtyResearchQueue(List<Run> runs){
        physical=List.copyOf(runs);
        order=physical.stream().sorted(Comparator.comparingInt(r->r.release()==0?Integer.MAX_VALUE:r.release())).toList();
        identity=physical.equals(order);
        start=runs.isEmpty()?Integer.MAX_VALUE:runs.get(0).from();
        ends=new int[runs.size()];int next=start,high=0;
        for(int i=0;i<order.size();i++){
            var r=order.get(i);ends[i]=next=Math.addExact(next,r.end()-r.from());high=Math.max(high,r.release());
        }
        epoch=high;
    }

    static final Comparator<Block> LOCK_ORDER=Comparator.comparingInt((Block b)->RealtyBuild.placementStage(b.defaultBlockState()))
            .thenComparingInt(b->BuiltInRegistries.BLOCK.getId(b));
    static RealtyResearchQueue grouped(int size,Map<Block,Integer> lockedCounts){
        if(lockedCounts.isEmpty())return EMPTY;
        int at=size;for(int n:lockedCounts.values()){if(n<=0)throw new IllegalArgumentException();at=Math.subtractExact(at,n);}
        if(at<0)throw new IllegalArgumentException();
        var runs=new ArrayList<Run>();
        for(var block:lockedCounts.keySet().stream().sorted(LOCK_ORDER).toList()){
            int end=Math.addExact(at,lockedCounts.get(block));runs.add(new Run(block,at,end,0));at=end;
        }
        return new RealtyResearchQueue(runs);
    }

    private int index(int logical){
        if(logical<start)return -1;
        int i=Arrays.binarySearch(ends,logical+1);
        i=i<0?-i-1:i;
        if(i>=order.size())throw new IndexOutOfBoundsException(logical);return i;
    }
    /** Aggregate only the logical prefix, in linear array passes rather than reconstructing each Step. */
    void countPrefix(int end,int[] ids,int[] counts){
        if(identity||end<=start){for(int i=0;i<end;i++)counts[ids[i]]++;return;}
        for(int i=0;i<start;i++)counts[ids[i]]++;
        int remaining=end-start;
        for(var r:order){
            int n=Math.min(remaining,r.end()-r.from());for(int i=r.from();i<r.from()+n;i++)counts[ids[i]]++;
            remaining-=n;if(remaining==0)return;
        }
    }
    boolean unreleased(int logical){int i=index(logical);return i>=0&&order.get(i).release()==0;}
    int physicalIndex(int logical){
        if(identity||logical<start)return logical;
        int i=index(logical);return order.get(i).from()+logical-(i==0?start:ends[i-1]);
    }
    int logicalIndex(int physicalIndex){
        if(identity || physicalIndex<start)return physicalIndex;
        // Only queried for the companion of a paired bed; runs are per distinct unstudied material.
        for(int i=0;i<order.size();i++){var r=order.get(i);if(physicalIndex>=r.from() && physicalIndex<r.end())
            return (i==0?start:ends[i-1])+physicalIndex-r.from();}
        throw new IndexOutOfBoundsException(physicalIndex);
    }
    RealtyResearchQueue release(Predicate<Block> learned){
        if(physical.isEmpty())return this;
        boolean changed=false;var next=new ArrayList<Run>(physical.size());
        for(var r:physical){
            if(r.release()==0&&learned.test(r.block())){r=new Run(r.block(),r.from(),r.end(),epoch+1);changed=true;}
            next.add(r);
        }
        return changed?new RealtyResearchQueue(next):this;
    }
    ListTag save(){
        var out=new ListTag();
        for(var r:physical){var t=new CompoundTag();t.putString("block",BuiltInRegistries.BLOCK.getKey(r.block()).toString());
            t.putInt("from",r.from());t.putInt("end",r.end());t.putInt("release",r.release());out.add(t);}
        return out;
    }
    static RealtyResearchQueue load(ListTag rows,int size,int cursor,IntFunction<Block> raw){
        if(rows.isEmpty()||rows.size()>size)throw new IllegalArgumentException("Invalid research runs");
        var runs=new ArrayList<Run>();var seen=new HashSet<Block>();var epochs=new TreeSet<Integer>();
        int last=-1;
        for(var tag:rows){
            var t=(CompoundTag)tag;
            var block=BuiltInRegistries.BLOCK.getOptional(Identifier.parse(t.getStringOr("block",""))).orElseThrow();
            int from=t.getIntOr("from",0),end=t.getIntOr("end",0),rank=t.getIntOr("release",0);
            if(!PortNbt.contains(t,"from",Tag.TAG_INT)||!PortNbt.contains(t,"end",Tag.TAG_INT)||!PortNbt.contains(t,"release",Tag.TAG_INT)||
                    from<0||last>=0&&last!=from||end<=from||end>size||rank<0||rank>rows.size()||!seen.add(block))
                throw new IllegalArgumentException("Invalid research run");
            for(int i=from;i<end;i++)if(raw.apply(i)!=block)throw new IllegalArgumentException("Wrong research run block");
            if(rank>0)epochs.add(rank);
            runs.add(new Run(block,from,end,rank));last=end;
        }
        if(last!=size||!epochs.isEmpty()&&epochs.last()!=epochs.size())throw new IllegalArgumentException("Invalid research run tail");
        var q=new RealtyResearchQueue(runs);
        if(cursor>0&&q.unreleased(cursor-1))throw new IllegalArgumentException("Unreleased progress");
        return q;
    }
}
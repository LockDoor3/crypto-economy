package com.sss.cryptoeconomy.realty;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.function.IntFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Frozen costs, positions and the original physical plan are NEVER rewritten for an active
 * job. Only the server's as-yet-unplaced logical suffix may change. The ordered swap journal
 * is part of the atomically published progress manifest, not another independently saved file.
 */
final class RealtyDependencyOrder {
    enum Decision { READY, INVALID, CYCLE, LIMIT }
    private static final int MAX_SWAPS=1_000_000;
    private final Int2IntOpenHashMap forward=new Int2IntOpenHashMap(), reverse=new Int2IntOpenHashMap();
    private final LongArrayList journal=new LongArrayList();
    private final IntOpenHashSet visitedHead=new IntOpenHashSet();
    private int lastFrom=-1;

    int slot(int logical){return forward.getOrDefault(logical,logical);}
    int logical(int slot){return reverse.getOrDefault(slot,slot);}
    boolean unchanged(){return journal.isEmpty();}
    long[] save(){return journal.toLongArray();}

    // A real native wall sign can support another wall sign (forceSolidOn), without a collision shape.
    static boolean plausible(BlockState attachment,BlockState support){
        if(support.isAir() || RealtyTechnicalBlocks.unsupportedOutput(support)
                || RealtyBuild.looseFluid(support) || RealtyBuild.aquaticPlant(support) || RealtyFirePlacement.fire(support))return false;
        return !(attachment.getBlock() instanceof WallSignBlock) || support.isSolid();
    }
    static boolean depends(RealtyBuild.Step attachment,RealtyBuild.Step support){
        var state=attachment.after();
        if(RealtyFirePlacement.fire(state))return RealtyFirePlacement.depends(attachment,support);
        var first=RealtyAttachmentSupport.direction(state);
        var second=RealtyAttachmentSupport.secondDirection(state);
        return first!=null && plausible(state,support.after())
                && (attachment.pos().relative(first).equals(support.pos())
                || second!=null && attachment.pos().relative(second).equals(support.pos()));
    }
    Decision check(int from,int to,int size,RealtyResearchQueue research,IntFunction<RealtyBuild.Step> step){
        if(from<lastFrom || from<0 || to<=from || to>=size || research.unreleased(from) || research.unreleased(to)
                || !depends(step.apply(from),step.apply(to)))return Decision.INVALID;
        if(journal.size()>=MAX_SWAPS)return Decision.LIMIT;
        // A same-cursor cycle cannot mutate or loop forever. Remember every physical slot that
        // has occupied this head until it advances. A retry/reload must not reset that guard.
        if(from==lastFrom && visitedHead.contains(slot(to)))return Decision.CYCLE;
        return Decision.READY;
    }
    private void set(int logical,int target){
        if(logical==target){forward.remove(logical);reverse.remove(target);}
        else {forward.put(logical,target);reverse.put(target,logical);}
    }
    private void transpose(int a,int b){
        int x=slot(a),y=slot(b);
        // Remove both old inverse entries before repopulating (they may point at each other).
        forward.remove(a);forward.remove(b);reverse.remove(x);reverse.remove(y);
        set(a,y);set(b,x);
    }
    void add(int from,int to){
        if(from!=lastFrom){lastFrom=from;visitedHead.clear();visitedHead.add(slot(from));}
        visitedHead.add(slot(to));
        transpose(from,to);journal.add(((long)from<<32)|(to&0xffffffffL));
    }
    /** Called only when the atomic publication failed; no world placement was attempted. */
    void undoLast(){
        long row=journal.removeLong(journal.size()-1);
        int a=(int)(row>>>32),b=(int)row;
        visitedHead.remove(slot(a));transpose(a,b);
        if(journal.isEmpty() || (int)(journal.getLong(journal.size()-1)>>>32)!=a){
            // Rebuilding this tiny per-head guard is unnecessary until a later cursor is seen.
            lastFrom=journal.isEmpty()?-1:(int)(journal.getLong(journal.size()-1)>>>32);
            visitedHead.clear();
            if(lastFrom>=0){
                // Undoing a first swap at a new head leaves earlier cursors permanently behind it.
                visitedHead.add(slot(lastFrom));
            }
        }
    }
    static RealtyDependencyOrder load(long[] rows,int progress,int size,RealtyResearchQueue research,
                                      IntFunction<RealtyBuild.Step> physical){
        if(rows.length==0 || rows.length>MAX_SWAPS)throw new IllegalArgumentException("Invalid attachment order journal");
        var out=new RealtyDependencyOrder();
        IntFunction<RealtyBuild.Step> logical=i->physical.apply(research.physicalIndex(out.slot(i)));
        for(long row:rows){
            int a=(int)(row>>>32),b=(int)row;
            if(a>progress || out.check(a,b,size,research,logical)!=Decision.READY)
                throw new IllegalArgumentException("Invalid attachment order permutation");
            out.add(a,b);
        }
        return out;
    }

    /** Stable native dependency-first ordering before funding, independently inside each
     * contiguous research run. Unreleased materials never enter the available prefix.
     * Cycles are left intact; the runtime guard reports them without mutation or payment. */
    static List<RealtyBuild.Step> orderNew(List<RealtyBuild.Step> plan,RealtyResearchQueue research){
        var index=RealtyAttachmentSupport.Index.build(plan);
        if(index.empty())return plan;
        int n=plan.size();var order=new int[n];var done=new BitSet(n);var active=new BitSet(n);
        int start=0,write=0;
        var groups=new ArrayList<Integer>();
        for(var run:research.physical)groups.add(run.from());
        groups.add(n);
        for(int end:groups){
            // explicit stack instead of Java recursion: gigantic malformed sign chains are legal inputs
            var stack=new ArrayDeque<Integer>();
            for(int i=start;i<end;i++){
                if(done.get(i))continue;
                stack.push(i);
                while(!stack.isEmpty()){
                    int head=stack.peek();
                    if(done.get(head)){stack.pop();continue;}
                    var step=plan.get(head);
                    int dependency=-1;
                    active.set(head);
                    var first=RealtyAttachmentSupport.direction(step.after());
                    var second=RealtyAttachmentSupport.secondDirection(step.after());
                    if(first!=null){
                        int a=index.plannedIndex(step.pos().relative(first));
                        if(a>=start && a<end && !active.get(a) && !done.get(a)
                                && plausible(step.after(),plan.get(a).after()))dependency=a;
                    }
                    if(dependency<0 && second!=null){
                        int b=index.plannedIndex(step.pos().relative(second));
                        if(b>=start && b<end && !active.get(b) && !done.get(b)
                                && plausible(step.after(),plan.get(b).after()))dependency=b;
                    }
                    if(dependency>=0){stack.push(dependency);continue;}
                    stack.pop();active.clear(head);done.set(head);order[write++]=head;
                }
            }
            start=end;
        }
        if(write!=n)throw new IllegalStateException("Incomplete attachment order");
        boolean same=true;for(int i=0;i<n;i++)if(order[i]!=i){same=false;break;}
        if(same)return plan;
        if(plan instanceof RealtyPackedPlan){
            var packed=new RealtyPackedPlan(n);
            for(int i=0;i<n;i++){var s=plan.get(order[i]);packed.setStep(i,s.pos(),s.before(),s.after(),s.cost(),s.breakFee());}
            return packed.freeze();
        }
        var result=new ArrayList<RealtyBuild.Step>(n);for(int i:order)result.add(plan.get(i));
        return result;
    }
}

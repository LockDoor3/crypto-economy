package com.sss.cryptoeconomy.realty;

import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Only verified vanilla attachments (and ascending rail sides). */
final class RealtyAttachmentSupport {
    /** These vanilla attachments have exactly one required backing face. Hanging signs, whose
     * supports can be on either side, and unknown mod behavior are intentionally not inferred. */
    static boolean wallAttachment(BlockState s){
        var b=s.getBlock();
        return (b instanceof WallSignBlock || b instanceof net.minecraft.world.level.block.WallTorchBlock
                || s.is(Blocks.REDSTONE_WALL_TORCH) || s.is(Blocks.LADDER)
                || b instanceof net.minecraft.world.level.block.WallBannerBlock
                || b instanceof net.minecraft.world.level.block.ButtonBlock && s.getValue(BlockStateProperties.ATTACH_FACE)==net.minecraft.world.level.block.state.properties.AttachFace.WALL)
                && "minecraft".equals(BuiltInRegistries.BLOCK.getKey(b).getNamespace());
    }

    static Direction direction(BlockState s) {
        if(RealtyRailPlacement.vanilla(s))return Direction.DOWN;
        if(s.is(Blocks.REDSTONE_WIRE)||s.is(Blocks.REPEATER)||s.is(Blocks.COMPARATOR))return Direction.DOWN;
        if(s.is(Blocks.LEVER))return switch(s.getValue(BlockStateProperties.ATTACH_FACE)){
            case FLOOR->Direction.DOWN; case CEILING->Direction.UP;
            case WALL->s.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
        };
        if(wallAttachment(s))
            return s.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
        return null;
    }

    static Direction secondDirection(BlockState s){return RealtyRailPlacement.slope(s);}

    /** null means all required supports survive; callers must check both chunks are loaded first. */
    static BlockPos missing(BlockState s,net.minecraft.world.level.LevelReader level,BlockPos pos){
        var first=direction(s);
        if(first==null)return null;
        if(!s.canSurvive(level,pos))return pos.relative(first);
        var second=secondDirection(s);
        if(second!=null&&!net.minecraft.world.level.block.Block.canSupportRigidBlock(level,pos.relative(second)))
            return pos.relative(second);
        return null;
    }

    // Keep only shared coordinates where a support is actually in the frozen non-air plan.
    // O(A) primitive memory for A attachments, no per-cell map or per-failed-step scan.
    static final class Index {
        private static final Index EMPTY=new Index(new long[0],new int[0]);
        private final long[] planned;
        private final int[] steps;
        private Index(long[] planned,int[] steps){this.planned=planned;this.steps=steps;}
        boolean empty(){return planned.length==0;}
        /** Physical plan row, not a cursor or a guessed world state. */
        int plannedIndex(BlockPos pos){int i=Arrays.binarySearch(planned,pos.asLong());return i<0?-1:steps[i];}
        boolean planned(BlockPos pos,BlockState attachment){
            var dir=direction(attachment);
            return dir!=null && planned(pos.relative(dir));
        }
        boolean planned(BlockPos support){return Arrays.binarySearch(planned,support.asLong())>=0;}
        static Index build(List<RealtyBuild.Step> steps){
            var packed=steps instanceof RealtyPackedPlan p?p:null;
            if(packed!=null&&!packed.hasAttachments())return EMPTY;
            int n=steps.size(),count=0;
            for(int i=0;i<n;i++){
                var state=packed!=null?packed.afterAt(i):steps.get(i).after();
                if(RealtyFirePlacement.fire(state))count+=RealtyFirePlacement.supports(state).length;
                else{
                    if(direction(state)!=null)count++;
                    if(secondDirection(state)!=null)count++;
                }
            }
            if(count==0)return EMPTY;
            var floors=new long[count];
            for(int i=0,j=0;i<n;i++){
                var state=packed!=null?packed.afterAt(i):steps.get(i).after();
                var pos=packed!=null?BlockPos.of(packed.positionAt(i)):steps.get(i).pos();
                if(RealtyFirePlacement.fire(state)){
                    for(var direction:RealtyFirePlacement.supports(state))floors[j++]=pos.relative(direction).asLong();
                    continue;
                }
                var d=direction(state);
                if(d==null)continue;
                floors[j++]=pos.relative(d).asLong();
                var second=secondDirection(state);
                if(second!=null)floors[j++]=pos.relative(second).asLong();
            }
            Arrays.sort(floors);
            int distinct=0;
            for(int i=0;i<floors.length;i++)if(i==0||floors[i]!=floors[i-1])floors[distinct++]=floors[i];
            var targets=new int[distinct];Arrays.fill(targets,-1);
            for(int i=0;i<n;i++){
                var state=packed!=null?packed.afterAt(i):steps.get(i).after();if(state.isAir())continue;
                int at=Arrays.binarySearch(floors,0,distinct,packed!=null?packed.positionAt(i):steps.get(i).pos().asLong());
                if(at>=0)targets[at]=i;
            }
            int kept=0;
            for(int i=0;i<distinct;i++)if(targets[i]>=0){floors[kept]=floors[i];targets[kept++]=targets[i];}
            return kept==0?EMPTY:new Index(Arrays.copyOf(floors,kept),Arrays.copyOf(targets,kept));
        }
    }
    private RealtyAttachmentSupport(){}
}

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
    static Direction direction(BlockState s) {
        if(RealtyRailPlacement.vanilla(s))return Direction.DOWN;
        if(s.is(Blocks.REDSTONE_WIRE)||s.is(Blocks.REPEATER)||s.is(Blocks.COMPARATOR))return Direction.DOWN;
        if(s.is(Blocks.LEVER))return switch(s.getValue(BlockStateProperties.ATTACH_FACE)){
            case FLOOR->Direction.DOWN; case CEILING->Direction.UP;
            case WALL->s.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite();
        };
        if(s.getBlock() instanceof WallSignBlock && "minecraft".equals(BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace()))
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
        private static final Index EMPTY=new Index(new long[0]);
        private final long[] planned;
        private Index(long[] planned){this.planned=planned;}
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
                if(direction(state)!=null)count++;
                if(secondDirection(state)!=null)count++;
            }
            if(count==0)return EMPTY;
            var floors=new long[count];
            for(int i=0,j=0;i<n;i++){
                var state=packed!=null?packed.afterAt(i):steps.get(i).after();
                var d=direction(state);
                if(d==null)continue;
                var pos=packed!=null?BlockPos.of(packed.positionAt(i)):steps.get(i).pos();
                floors[j++]=pos.relative(d).asLong();
                var second=secondDirection(state);
                if(second!=null)floors[j++]=pos.relative(second).asLong();
            }
            Arrays.sort(floors);
            var found=new BitSet(count);
            for(int i=0;i<n;i++){
                var state=packed!=null?packed.afterAt(i):steps.get(i).after();if(state.isAir())continue;
                int at=Arrays.binarySearch(floors,packed!=null?packed.positionAt(i):steps.get(i).pos().asLong());
                if(at>=0)found.set(at);
            }
            int kept=0;
            for(int i=found.nextSetBit(0);i>=0;i=found.nextSetBit(i+1))floors[kept++]=floors[i];
            return kept==0?EMPTY:new Index(kept==floors.length?floors:Arrays.copyOf(floors,kept));
        }
    }
    private RealtyAttachmentSupport(){}
}

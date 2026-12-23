package com.sss.cryptoeconomy.realty;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** A touched bed half must have its reciprocal half in the confirmed change list, not just in its bounding box. */
final class RealtyBedFootprint {
    private Long2ObjectOpenHashMap<BlockState> waiting;
    boolean accept(BlockPos pos,BlockState before) {
        if(!RealtyContainerRemoval.bed(before))return true;
        if(waiting==null)waiting=new Long2ObjectOpenHashMap<>();
        var expected=waiting.remove(pos.asLong());
        if(expected!=null)return expected==before;
        long other=RealtyContainerRemoval.mate(pos,before).asLong();
        return waiting.putIfAbsent(other,RealtyContainerRemoval.mateState(before))==null;
    }
    BlockPos missing(){return waiting==null||waiting.isEmpty()?null:BlockPos.of(waiting.keySet().iterator().nextLong());}
}

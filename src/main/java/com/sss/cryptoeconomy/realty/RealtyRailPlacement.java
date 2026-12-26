package com.sss.cryptoeconomy.realty;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** A blueprint already specifies rail geometry, unlike an item placed by the player's hand. */
final class RealtyRailPlacement {
    private RealtyRailPlacement(){}
    static boolean vanilla(BlockState s){
        return s.is(Blocks.RAIL)||s.is(Blocks.POWERED_RAIL)||s.is(Blocks.ACTIVATOR_RAIL)||s.is(Blocks.DETECTOR_RAIL);
    }
    static Direction slope(BlockState s){
        if(!vanilla(s))return null;
        return switch(s.getValue(((BaseRailBlock)s.getBlock()).getShapeProperty())){
            case ASCENDING_NORTH -> Direction.NORTH; case ASCENDING_SOUTH -> Direction.SOUTH;
            case ASCENDING_EAST -> Direction.EAST; case ASCENDING_WEST -> Direction.WEST;
            default -> null;
        };
    }
    /** These MC versions do not have UPDATE_SKIP_ON_PLACE: the native first placement chooses its own
     * shape. Reapply only the quoted geometry to the very same rail, preserving local signal/water.
     * Same-block writes do not call the initial-placement hook again. Never overwrite another block. */
    static boolean place(ServerLevel level,BlockPos pos,BlockState desired,int flags){
        if(!vanilla(desired))return level.setBlock(pos,desired,flags);
        if(!level.setBlock(pos,initialState(desired),flags))return false;
        BlockState observed=level.getBlockState(pos);
        if(!observed.is(desired.getBlock())||level.getBlockEntity(pos)!=null)return false;
        var shape=((BaseRailBlock)desired.getBlock()).getShapeProperty();
        return observed.getValue(shape)==desired.getValue(shape)||level.setBlock(pos,observed.setValue(shape,desired.getValue(shape)),flags);
    }
    static BlockState initialState(BlockState s){
        // Detector rail and other signal states must remain derived from the new world.
        return vanilla(s)&&s.hasProperty(BlockStateProperties.POWERED)?s.setValue(BlockStateProperties.POWERED,false):s;
    }
    static void refreshPower(ServerLevel level,BlockPos pos,BlockState placed){
        // This is the ordinary native neighbor signal refresh, NOT re-running shape auto-placement.
        // Detector rail uses vanilla entityInside for subsequent cart detection.
        if(placed.is(Blocks.POWERED_RAIL)||placed.is(Blocks.ACTIVATOR_RAIL))
            level.neighborChanged(pos,placed.getBlock(),pos);
    }
    static boolean rollbackMismatch(ServerLevel level,BlockPos pos,BlockState desired,BlockState before,BlockState now){
        // Never erase a different block, device, or rail already present before this transaction.
        if(!vanilla(desired)||!now.is(desired.getBlock())||before==now||level.getBlockEntity(pos)!=null)return false;
        if(!before.isAir())return false; // Only an untouched original AIR cell can be rolled back this way.
        return level.setBlock(pos,before,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS)
                &&level.getBlockState(pos)==before;
    }
}

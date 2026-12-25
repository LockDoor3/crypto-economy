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
    static int flags(BlockState s,int base){return vanilla(s)?base|Block.UPDATE_SKIP_ON_PLACE:base;}
    static BlockState initialState(BlockState s){
        // Detector rail and other signal states must remain derived from the new world.
        return vanilla(s)&&s.hasProperty(BlockStateProperties.POWERED)?s.setValue(BlockStateProperties.POWERED,false):s;
    }
    static void refreshPower(ServerLevel level,BlockPos pos,BlockState placed){
        // This is the ordinary native neighbor signal refresh, NOT re-running shape auto-placement.
        // Detector rail uses vanilla entityInside for subsequent cart detection.
        if(placed.is(Blocks.POWERED_RAIL)||placed.is(Blocks.ACTIVATOR_RAIL))
            level.neighborChanged(placed,pos,placed.getBlock(),null,false);
    }
    static boolean rollbackMismatch(ServerLevel level,BlockPos pos,BlockState desired,BlockState before,BlockState now){
        // Never erase a different block, device, or rail already present before this transaction.
        if(!vanilla(desired)||!now.is(desired.getBlock())||before==now||level.getBlockEntity(pos)!=null)return false;
        if(!before.isAir())return false; // Only an untouched original AIR cell can be rolled back this way.
        return level.setBlock(pos,before,Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS|Block.UPDATE_SKIP_ON_PLACE)
                &&level.getBlockState(pos)==before;
    }
}

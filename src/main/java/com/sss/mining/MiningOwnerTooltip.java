package com.sss.mining;

import com.sss.cryptoeconomy.BlockOwnerTooltip;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class MiningOwnerTooltip {
    private MiningOwnerTooltip() {}
    public static Class<? extends Block> blockClass(){return Rack.class;}
    // Jade 11 requires block entity types for common providers.
    public static java.util.List<Class<? extends BlockEntity>> entityClasses(){return java.util.List.of(Rig.class,ServerRackTop.class);}
    /** Narrow, read-only view of installed mining devices. Never expose the payout recipient. */
    public static BlockOwnerTooltip.Identity identity(ServerLevel level,BlockPos pos,BlockEntity entity){
        if(entity==null||entity.isRemoved()||entity.getLevel()!=level||!pos.equals(entity.getBlockPos())
                ||!level.getServer().isSameThread()||!level.hasChunkAt(pos)||level.getBlockEntity(pos)!=entity)return null;
        var state=level.getBlockState(pos);
        if(entity instanceof Rig rig){
            if(!state.is(Mining.RACK.get())&&!state.is(Mining.ASIC.get())
                    &&(!state.is(Mining.SERVER_RACK.get())||ServerRack.upper(state)))return null;
            return new BlockOwnerTooltip.Identity(rig.owner,rig.ownerName);
        }
        if(!(entity instanceof ServerRackTop)||!state.is(Mining.SERVER_RACK.get())||!ServerRack.upper(state))return null;
        var lower=pos.below();
        if(!level.hasChunkAt(lower))return null;
        var bottomState=level.getBlockState(lower);
        if(!bottomState.is(Mining.SERVER_RACK.get())||ServerRack.upper(bottomState)
                ||bottomState.getValue(Rack.FACE)!=state.getValue(Rack.FACE))return null;
        var bottom=level.getBlockEntity(lower);
        if(!(bottom instanceof Rig rig)||rig.isRemoved()||rig.getLevel()!=level
                ||!lower.equals(rig.getBlockPos())||!rig.serverRack()||ServerRack.upper(rig.getBlockState()))return null;
        return new BlockOwnerTooltip.Identity(rig.owner,rig.ownerName);
    }
}

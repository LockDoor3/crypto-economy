package com.sss.mining;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

/** The top is only a network endpoint. It never stores items, owns power or runs mining ticks. */
final class ServerRackTop extends BlockEntity {
    private ResourceHandler<ItemResource> compute;
    private long generation;

    ServerRackTop(BlockPos pos,BlockState state){
        super(Mining.SERVER_TOP.get(),pos,state);
        compute=makePort();
    }
    private ResourceHandler<ItemResource> makePort(){
        long current=generation;
        return new ComputeItemPort(()->{
            if(current!=generation||isRemoved()||level==null||level.isClientSide()
                    ||level.getServer()==null||!level.getServer().isSameThread())return null;
            // Directly below is in the same chunk. Do not retain the old rig across removal or rotation.
            var be=level.getBlockEntity(worldPosition.below());
            return be instanceof Rig rig&&rig.serverRack()&&!ServerRack.upper(rig.getBlockState())&&rig.io.live()?rig.io:null;
        });
    }
    ResourceHandler<ItemResource> computePort(Direction side){return compute;}
    @Override public void setRemoved(){
        super.setRemoved();generation++;
        if(level!=null&&!level.isClientSide())level.invalidateCapabilities(worldPosition);
    }
    @Override public void clearRemoved(){
        super.clearRemoved();compute=makePort();
        if(level!=null&&!level.isClientSide())level.invalidateCapabilities(worldPosition);
    }
}

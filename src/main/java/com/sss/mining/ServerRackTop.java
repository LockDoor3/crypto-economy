package com.sss.mining;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;

/** The top is only a network endpoint. It never stores items, owns power or runs mining ticks. */
final class ServerRackTop extends BlockEntity {
    private LazyOptional<IItemHandler> compute;
    private long generation;

    ServerRackTop(BlockPos pos,BlockState state){
        super(Mining.SERVER_TOP.get(),pos,state);
        compute=makePort();
    }
    private LazyOptional<IItemHandler> makePort(){
        long current=generation;
        return LazyOptional.of(()->new ComputeItemPort(()->{
            if(current!=generation||isRemoved()||level==null||level.isClientSide
                    ||level.getServer()==null||!level.getServer().isSameThread())return null;
            // Directly below is in the same chunk. Do not retain the old rig across removal or rotation.
            var be=level.getBlockEntity(worldPosition.below());
            return be instanceof Rig rig&&rig.serverRack()&&!ServerRack.upper(rig.getBlockState())&&rig.io.live()?rig.io:null;
        }));
    }
    LazyOptional<IItemHandler> computePort(Direction side){return compute;}
    @Override public <T> LazyOptional<T> getCapability(Capability<T> cap,Direction side){
        if(cap==ForgeCapabilities.ITEM_HANDLER)return computePort(side).cast();
        return super.getCapability(cap,side);
    }
    @Override public void invalidateCaps(){
        super.invalidateCaps();
        generation++;
        compute.invalidate();
    }
    @Override public void reviveCaps(){
        super.reviveCaps();
        compute=makePort();
    }
}

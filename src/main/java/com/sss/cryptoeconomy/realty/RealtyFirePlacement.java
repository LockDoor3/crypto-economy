package com.sss.cryptoeconomy.realty;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.SoulFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Native ignition geometry and scoped protection against technical portal creation. */
@EventBusSubscriber(modid="crypto_economy")
public final class RealtyFirePlacement {
    private RealtyFirePlacement(){}
    private record Scope(ServerLevel level,BlockPos pos){}
    private static final ThreadLocal<Scope> SCOPE=new ThreadLocal<>();
    static boolean fire(BlockState state){return state.is(Blocks.FIRE)||state.is(Blocks.SOUL_FIRE);}
    static boolean sameFire(BlockState desired,BlockState observed){
        return fire(desired)&&desired.getBlock()==observed.getBlock();
    }
    private static final Direction[] SOUL={Direction.DOWN};
    private static final Direction[] NORMAL={Direction.DOWN,Direction.NORTH,Direction.SOUTH,Direction.WEST,Direction.EAST,Direction.UP};
    static Direction[] supports(BlockState state){return state.is(Blocks.SOUL_FIRE)?SOUL:NORMAL;}
    static boolean loaded(ServerLevel level,BlockPos pos,BlockState flame){
        for(var direction:supports(flame))if(RealtyChunkReadiness.loadedChunk(level,pos.relative(direction))==null)return false;
        return true;
    }
    static boolean candidate(BlockState flame,BlockState support,ServerLevel level,BlockPos pos,Direction direction){
        if(!fire(flame)||support.isAir()||fire(support)||RealtyBuild.looseFluid(support))return false;
        if(flame.is(Blocks.SOUL_FIRE))return direction==Direction.DOWN&&SoulFireBlock.canSurviveOnBlock(support);
        return direction==Direction.DOWN&&support.isFaceSturdy(level,pos,Direction.UP)||support.isFlammable(level,pos,direction.getOpposite());
    }
    static boolean depends(RealtyBuild.Step flame,RealtyBuild.Step support){
        if(!fire(flame.after())||support.after().isAir()||fire(support.after())||RealtyTechnicalBlocks.unsupportedOutput(support.after())
                ||RealtyBuild.looseFluid(support.after())||RealtyBuild.aquaticPlant(support.after()))return false;
        for(var dir:supports(flame.after()))if(flame.pos().relative(dir).equals(support.pos()))return true;
        return false;
    }
    static boolean setBlock(ServerLevel level,BlockPos pos,BlockState state,int flags){
        if(!fire(state))return level.setBlock(pos,state,flags);
        if(!loaded(level,pos,state)||!state.canSurvive(level,pos))return false;
        // A fire's side flags are calculated by native placement, not frozen as world geometry.
        BlockState nativeState=BaseFireBlock.getState(level,pos);
        if(sameFire(state,nativeState)){
            if(state.is(Blocks.FIRE))nativeState=nativeState.setValue(FireBlock.AGE,state.getValue(FireBlock.AGE));
            state=nativeState;
        }
        Scope previous=SCOPE.get();
        SCOPE.set(new Scope(level,pos.immutable()));
        try{return level.setBlock(pos,state,flags);}
        finally{
            if(previous==null)SCOPE.remove();else SCOPE.set(previous);
        }
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void onPortal(BlockEvent.PortalSpawnEvent event){
        Scope here=SCOPE.get();
        if(here!=null&&here.level()==event.getLevel()&&here.pos().equals(event.getPos()))event.setCanceled(true);
    }
}

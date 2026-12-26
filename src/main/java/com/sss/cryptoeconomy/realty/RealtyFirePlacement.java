package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.CryptoEconomy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.SoulFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.eventbus.api.EventPriority;

/** Construction places only the specified flame cell; native support and fire ticks stay enabled. */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid=CryptoEconomy.ID,bus=net.minecraftforge.fml.common.Mod.EventBusSubscriber.Bus.FORGE)
public final class RealtyFirePlacement {
    private RealtyFirePlacement(){}
    private static final Direction[] SOUL={Direction.DOWN};
    private static final Direction[] NORMAL={Direction.DOWN,Direction.NORTH,Direction.SOUTH,Direction.WEST,Direction.EAST,Direction.UP};
    private record Scope(ServerLevel level,BlockPos pos){}
    private static final ThreadLocal<Scope> PORTAL_SCOPE=new ThreadLocal<>();

    static boolean fire(BlockState state){return state.is(Blocks.FIRE)||state.is(Blocks.SOUL_FIRE);}
    static boolean sameType(BlockState wanted,BlockState found){return fire(wanted)&&found.is(wanted.getBlock());}
    static Direction[] supports(BlockState state){return state.is(Blocks.SOUL_FIRE)?SOUL:NORMAL;}
    static boolean loaded(ServerLevel level,BlockPos pos,BlockState flame){
        for(var direction:supports(flame))
            if(RealtyChunkReadiness.loadedChunk(level,pos.relative(direction))==null)return false;
        return true;
    }
    static boolean candidate(BlockState flame,BlockState support,ServerLevel level,BlockPos pos,Direction direction){
        if(!fire(flame)||support.isAir()||fire(support)||RealtyBuild.looseFluid(support))return false;
        if(flame.is(Blocks.SOUL_FIRE))return direction==Direction.DOWN&&SoulFireBlock.canSurviveOnBlock(support);
        // FireBlock.canSurvive: sturdy upper face below, OR flammable in any adjacent direction.
        return direction==Direction.DOWN&&support.isFaceSturdy(level,pos,Direction.UP)
                || support.isFlammable(level,pos,direction.getOpposite());
    }
    static boolean depends(RealtyBuild.Step flame,RealtyBuild.Step support){
        if(!fire(flame.after())||support.after().isAir()||fire(support.after())||RealtyTechnicalBlocks.unsupportedOutput(support.after())
                ||RealtyBuild.looseFluid(support.after())||RealtyBuild.aquaticPlant(support.after()))return false;
        // Durable mapping proves the exact adjacency; actual native support is rechecked on-world.
        for(var direction:supports(flame.after()))if(flame.pos().relative(direction).equals(support.pos()))return true;
        return false;
    }

    static boolean place(ServerLevel level,BlockPos pos,BlockState desired,int flags){
        if(!fire(desired))return RealtyRailPlacement.place(level,pos,desired,flags);
        if(!loaded(level,pos,desired)||!desired.canSurvive(level,pos))return false;
        var nativeState=BaseFireBlock.getState(level,pos);
        // Recompute ordinary flame geometry only when the native type equals the immutable target.
        // Never silently substitute regular fire with soul fire or the reverse.
        var state=sameType(desired,nativeState)?nativeState:desired;
        if(state.is(Blocks.FIRE)&&state.hasProperty(FireBlock.AGE))state=state.setValue(FireBlock.AGE,desired.getValue(FireBlock.AGE));
        var previous=PORTAL_SCOPE.get();
        PORTAL_SCOPE.set(new Scope(level,pos.immutable()));
        try{return level.setBlock(pos,state,flags);}
        finally{if(previous==null)PORTAL_SCOPE.remove();else PORTAL_SCOPE.set(previous);}
    }

    /** Vanilla may make an entire portal as a side effect of onPlace. Only this one
     * Realty placement is scoped; a player's flint, lava, and other fires remain vanilla. */
    @SubscribeEvent(priority=EventPriority.LOWEST,receiveCanceled=true)
    public static void onPortal(BlockEvent.PortalSpawnEvent event){
        var scope=PORTAL_SCOPE.get();
        if(scope!=null && event.getLevel()==scope.level() && event.getPos().equals(scope.pos()))event.setCanceled(true);
    }
}

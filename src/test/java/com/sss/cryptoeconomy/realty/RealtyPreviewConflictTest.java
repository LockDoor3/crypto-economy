package com.sss.cryptoeconomy.realty;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class RealtyPreviewConflictTest {
    private static void expect(boolean expected,BlockState existing,BlockState target,boolean entity){
        if(RealtyPreview.marksConflict(existing,target,entity)!=expected)
            throw new AssertionError(existing+" -> "+target+"; block entity="+entity);
    }

    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();
        net.minecraft.SharedConstants.tryDetectVersion();
        var boot=net.minecraft.server.Bootstrap.class.getDeclaredField("isBootstrapped");
        boot.setAccessible(true);boot.setBoolean(null,true);
        net.minecraft.core.registries.BuiltInRegistries.bootStrap();
        var stone=Blocks.STONE.defaultBlockState();var source=Blocks.WATER.defaultBlockState();
        var wet=Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
        var lava=Blocks.LAVA.defaultBlockState();
        for(var liquid:java.util.List.of(source,lava))for(int level=1;level<=15;level++){
            var flow=liquid.setValue(LiquidBlock.LEVEL,level);
            expect(false,flow,stone,false);expect(true,flow,stone,true);
        }
        expect(true,source,stone,false);expect(false,source,wet,false);
        expect(true,source,wet,true);expect(true,source,Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true),false);
        expect(true,wet,stone,false);expect(true,Blocks.LAVA.defaultBlockState(),stone,false);
        expect(true,lava,wet,false);
        expect(true,lava.setValue(LiquidBlock.LEVEL,7),Blocks.BARRIER.defaultBlockState(),false);
        expect(true,stone,wet,false);expect(false,Blocks.AIR.defaultBlockState(),stone,false);
        System.out.println("PASS: 70 hologram occupancy cases, all 15 moving water/lava levels with and without a block entity.");
    }
}

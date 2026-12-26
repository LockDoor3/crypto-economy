package com.sss.cryptoeconomy.realty;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class RealtyWaterPreviewConflictTest {
    private static void must(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var water=Blocks.WATER.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();
        var wet=Blocks.QUARTZ_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
        var wetChest=Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
        // Standalone Forge bootstrap skips state caches; initialize the real vanilla fluid states.
        water.initCache();wet.initCache();wetChest.initCache();stone.initCache();
        must(!RealtyPreview.marksConflict(Blocks.AIR.defaultBlockState(),stone,false),"AIR no conflict");
        for(int i=1;i<=15;i++){
            var flow=water.setValue(LiquidBlock.LEVEL,i);
            must(!RealtyPreview.marksConflict(flow,stone,false),"moving water not red "+i);
            must(RealtyPreview.marksConflict(flow,stone,true),"unexpected device protected");
            must(!RealtyPreview.marksConflict(Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL,i),stone,false),"moving lava has no removal charge or conflict");
        }
        must(RealtyPreview.marksConflict(water,stone,false),"source still conflicts with dry destination");
        must(!RealtyPreview.marksConflict(water,wet,false),"retained source no conflict");
        must(RealtyPreview.marksConflict(water,wetChest,false),"container source protected");
        must(RealtyPreview.marksConflict(wet,stone,false),"existing solid remains occupied");
        must(RealtyPreview.marksConflict(stone,wet,false),"solid unchanged");
        System.out.println("PASS: preview red-conflict predicate agrees with server water quote (51 cases).");
    }
}

package com.sss.cryptoeconomy.realty;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Material-row/filter identity, never an identity for a placement step or payment receipt. */
final class RealtyMaterialIdentity {
    private RealtyMaterialIdentity(){}
    static ResourceLocation blockId(BlockState state){return BuiltInRegistries.BLOCK.getKey(state.getBlock());}
    static ResourceLocation groupId(BlockState state){
        // Native kelp top and body each drop exactly one kelp item.
        if(state.is(Blocks.KELP_PLANT))return BuiltInRegistries.BLOCK.getKey(Blocks.KELP);
        var material=RealtyBlockMaterial.of(state);
        // Native standing/wall forms (e.g. torches and signs) are the same material.
        // Leave cauldrons, dripleaf stems and other alternate placement forms separate.
        if(material!=null&&!material.special()&&material.first() instanceof StandingAndWallBlockItem item){
            var standing=item.getBlock();
            if(material.equals(RealtyBlockMaterial.of(standing.defaultBlockState())))
                return BuiltInRegistries.BLOCK.getKey(standing);
        }
        return blockId(state);
    }
}

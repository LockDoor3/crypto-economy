package com.sss.cryptoeconomy.realty;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.block.state.BlockState;

/** A material-row/filter identity, never an identity for a placement step or payment receipt. */
final class RealtyMaterialIdentity {
    private RealtyMaterialIdentity(){}
    static Identifier blockId(BlockState state){return BuiltInRegistries.BLOCK.getKey(state.getBlock());}
    static Identifier groupId(BlockState state){
        // A kelp body is one unit of the same harvested material as the top.
        if(state.is(net.minecraft.world.level.block.Blocks.KELP_PLANT))
            return BuiltInRegistries.BLOCK.getKey(net.minecraft.world.level.block.Blocks.KELP);
        var material=RealtyBlockMaterial.of(state);
        // Native standing/wall items are a genuine single material (torches, signs, banners,
        // heads and coral fans). Do not merge unrelated alternative-placement forms, such as
        // filled cauldrons or dripleaf stems; their separate semantics/stock rules stay intact.
        if(material!=null&&!material.special()&&material.first() instanceof StandingAndWallBlockItem item){
            var standing=item.getBlock();
            if(material.equals(RealtyBlockMaterial.of(standing.defaultBlockState())))
                return BuiltInRegistries.BLOCK.getKey(standing);
        }
        return blockId(state);
    }
}

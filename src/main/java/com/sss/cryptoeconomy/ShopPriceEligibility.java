package com.sss.cryptoeconomy;

import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

/** The listed vanilla blocks and resources cannot enter the virtual USDT price catalogue from any price source. */
final class ShopPriceEligibility {
    // Exact vanilla IDs only: unrelated items and modded items stay independent of these exclusions.
    private static final Set<String> UNPRICED_VANILLA=Set.of(
            "coal_ore","deepslate_coal_ore","copper_ore","deepslate_copper_ore",
            "iron_ore","deepslate_iron_ore","gold_ore","deepslate_gold_ore",
            "redstone_ore","deepslate_redstone_ore","lapis_ore","deepslate_lapis_ore",
            "diamond_ore","deepslate_diamond_ore","emerald_ore","deepslate_emerald_ore",
            "nether_gold_ore","nether_quartz_ore","ancient_debris",
            "raw_iron","raw_copper","raw_gold","raw_iron_block","raw_copper_block","raw_gold_block","farmland","dried_ghast");

    private ShopPriceEligibility(){}

    static boolean unpricedVanillaItem(Identifier id){
        return id!=null&&"minecraft".equals(id.getNamespace())&&UNPRICED_VANILLA.contains(id.getPath());
    }

    static boolean unpricedItem(Item item){
        return item!=null&&unpricedVanillaItem(BuiltInRegistries.ITEM.getKey(item));
    }
}

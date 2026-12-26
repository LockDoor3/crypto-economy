package com.sss.cryptoeconomy;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;

public final class ShopOrePricingTest {
    public static void main(String[] args) throws ReflectiveOperationException {
        for(String kind:List.of("coal","iron","copper","gold","redstone","emerald","lapis","diamond")){
            for(String prefix:List.of("","deepslate_")){
                check(ShopPriceEligibility.unpricedVanillaItem(id("minecraft:"+prefix+kind+"_ore")),prefix+kind+" ore");
            }
        }
        for(String path:List.of("nether_gold_ore","nether_quartz_ore","ancient_debris",
                "raw_copper","raw_iron","raw_gold","raw_copper_block","raw_iron_block","raw_gold_block","farmland","dried_ghast")){
            check(ShopPriceEligibility.unpricedVanillaItem(id("minecraft:"+path)),path);
        }
        for(String path:List.of("gilded_blackstone","iron_ingot","copper_ingot","gold_ingot","coal",
                "diamond","emerald","lapis_lazuli","redstone","quartz","netherite_scrap","netherite_ingot",
                "iron_block","gold_block","copper_block","ghast_tear","soul_sand")){
            check(!ShopPriceEligibility.unpricedVanillaItem(id("minecraft:"+path)),path+" remains price-eligible");
        }
        for(String path : List.of("decorative_ore","copper_ore","raw_copper_block","ancient_debris","farmland","dried_ghast")){
            check(!ShopPriceEligibility.unpricedVanillaItem(id("example:"+path)),path+" in a mod remains price-eligible");
        }
        if(args.length>0&&"--registry".equals(args[0])) checkRegistryTags();
        System.out.println("Vanilla ore/raw forms, refined materials and modded scope checks passed.");
    }

    private static void checkRegistryTags() throws ReflectiveOperationException {
        PortVanillaFixtures.ensureBootstrapped();
        var iron=Items.IRON_ORE;
        check(ShopPriceEligibility.unpricedItem(iron),"registered vanilla ore without Forge tags");
        check(ShopPriceEligibility.unpricedItem(Items.RAW_COPPER_BLOCK),"registered natural vein block");
        check(!ShopPriceEligibility.unpricedItem(Items.QUARTZ),"quartz is a refined drop");
        check(!ShopPriceEligibility.unpricedItem(Items.GILDED_BLACKSTONE),"not an ore by default");
        check(!ShopPriceEligibility.unpricedItem(Items.IRON_INGOT),"refined iron remains eligible");
    }

    private static Identifier id(String key){return Identifier.tryParse(key);}

    private static void check(boolean pass,String what){if(!pass)throw new AssertionError(what);}
}

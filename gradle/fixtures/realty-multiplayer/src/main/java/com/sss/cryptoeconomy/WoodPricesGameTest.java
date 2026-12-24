package com.sss.cryptoeconomy;

import java.math.BigInteger;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Actual server price/offer/material-catalogue parity for the wood rebalance. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public class WoodPricesGameTest {
    private static void price(GameTestHelper h,String name,long cents){
        var server=h.getLevel().getServer();
        var item=BuiltInRegistries.ITEM.getOptional(ResourceLocation.withDefaultNamespace(name)).orElseThrow();
        var expected=BigInteger.valueOf(cents);
        var offer=LaptopCatalog.shopOffer(server,new ItemStack(item));
        h.assertTrue(expected.equals(RecipePrices.unitPrices(server).get(item)),name+" solver expected "+cents);
        h.assertTrue(offer!=null&&expected.equals(offer.cents()),name+" shop expected "+cents+" got "+offer);
        h.assertTrue(expected.equals(ShopMaterialPrice.cents(server,item,1)),name+" material quote expected "+cents);
    }

    @GameTest(template="empty",batch="wood_prices",timeoutTicks=300)
    public static void actualWoodPrices(GameTestHelper h){
        String[] trees={"oak","spruce","birch","jungle","acacia","dark_oak","mangrove","cherry","crimson","warped"};
        for(String tree:trees){
            boolean nether=tree.equals("crimson")||tree.equals("warped");
            for(String form:nether?new String[]{"stem","hyphae"}:new String[]{"log","wood"}){
                price(h,tree+"_"+form,16);price(h,"stripped_"+tree+"_"+form,16);
            }
            price(h,tree+"_planks",4);
            price(h,tree+"_slab",2);price(h,tree+"_stairs",6);
            price(h,tree+"_fence",6);price(h,tree+"_door",8);
        }
        price(h,"stick",2);price(h,"oak_boat",20);price(h,"oak_sign",8);
        price(h,"chest",32);price(h,"crafting_table",16);price(h,"crafter",1495);
        price(h,"charcoal",18);price(h,"campfire",72);price(h,"soul_campfire",103);
        price(h,"lantern",229);price(h,"soul_lantern",241);
        price(h,"bamboo",32);price(h,"bamboo_block",288);price(h,"bamboo_planks",8);price(h,"bamboo_mosaic",8);
        price(h,"diamond",8192);price(h,"gold_ingot",2048);price(h,"iron_ingot",256);
        h.succeed();
    }
}

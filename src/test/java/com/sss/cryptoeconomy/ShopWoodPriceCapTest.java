package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.RecipePrices.Choice;
import com.sss.cryptoeconomy.RecipePrices.Formula;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Whole-cent trade prices for affected recipes without changing unrelated or fractional valuations. */
public final class ShopWoodPriceCapTest {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        var initialized=Bootstrap.class.getDeclaredField("isBootstrapped");
        initialized.setAccessible(true);
        initialized.setBoolean(null,true);
        PortVanillaFixtures.prepareOfflineLoader();
        BuiltInRegistries.bootStrap();
        var map=Map.of(Items.STICK,n(2),Items.OAK_PLANKS,n(4),Items.IRON_NUGGET,n(28),
                Items.TORCH,n(6),Items.LANTERN,n(233),Items.CHAIN,n(471),Items.GOLD_INGOT,n(2048));
        // Process chain first to exercise propagation across passes; include an unrelated fixed output.
        var recipes=List.of(formula(Items.CHAIN,1,Items.LANTERN,Items.LANTERN),
                formula(Items.LANTERN,1,Items.TORCH,Items.IRON_NUGGET,Items.IRON_NUGGET,
                        Items.IRON_NUGGET,Items.IRON_NUGGET,Items.IRON_NUGGET,Items.IRON_NUGGET,
                        Items.IRON_NUGGET,Items.IRON_NUGGET),
                formula(Items.TORCH,1,Items.OAK_PLANKS,Items.STICK),
                formula(Items.GOLD_INGOT,1,Items.OAK_PLANKS),
                formula(Items.SPRUCE_PLANKS,1,Items.STICK));
        var after=RecipePrices.capWoodDerivedPrices(map,recipes,Set.of(Items.LANTERN,Items.CHAIN,Items.SPRUCE_PLANKS));
        check(after,Items.LANTERN,230);check(after,Items.CHAIN,460);
        check(after,Items.GOLD_INGOT,2048);check(after,Items.TORCH,6);
        if(after.containsKey(Items.SPRUCE_PLANKS))throw new AssertionError("Unpriced output became purchasable");
        if(map.get(Items.LANTERN).intValue()!=233)throw new AssertionError("Input snapshot changed");
        var tiny=RecipePrices.capWoodDerivedPrices(Map.of(Items.STICK,n(2),Items.OAK_BUTTON,n(1)),
                List.of(formula(Items.OAK_BUTTON,4,Items.STICK)),Set.of(Items.OAK_BUTTON));
        if(tiny.containsKey(Items.OAK_BUTTON))throw new AssertionError("Sub-cent output must not have a one-cent offer");
        System.out.println("Wood price cap: propagation, unrelated base, hidden/unpriced output and sub-cent guard passed.");
    }
    private static BigInteger n(int value){return BigInteger.valueOf(value);}
    private static Formula formula(Item output,int count,Item... slots){
        return new Formula(output,count,java.util.Arrays.stream(slots)
                .map(item->List.of(Choice.consumed(item))).toList(),0);
    }
    private static void check(Map<Item,BigInteger> map,Item item,int expected){
        if(!n(expected).equals(map.get(item)))throw new AssertionError(item+" expected "+expected+" got "+map.get(item));
    }
}

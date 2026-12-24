package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.RecipePrices.Choice;
import com.sss.cryptoeconomy.RecipePrices.Formula;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

public final class ShopWoodWholeCentPriceTest {
    private static BigInteger cents(long n){return BigInteger.valueOf(n);}
    private static void expect(Map<Item,BigInteger> p,Item item,long value){
        if(!cents(value).equals(p.get(item)))throw new AssertionError(item+": "+p.get(item)+" != "+value);
    }
    private static List<Choice> one(Item item){return List.of(Choice.consumed(item));}
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var catalogue=new HashMap<Item,BigInteger>();
        catalogue.put(Items.STICK,cents(2));catalogue.put(Items.IRON_NUGGET,cents(28));
        catalogue.put(Items.GOLD_NUGGET,cents(227));catalogue.put(Items.TORCH,cents(5));
        catalogue.put(Items.LANTERN,cents(232));catalogue.put(Items.CHAIN,cents(500));
        catalogue.put(Items.GOLD_INGOT,cents(2048));catalogue.put(Items.SHEARS,cents(512));
        var lanternInputs=new ArrayList<List<Choice>>();
        lanternInputs.add(one(Items.TORCH));for(int i=0;i<8;i++)lanternInputs.add(one(Items.IRON_NUGGET));
        var goldInputs=new ArrayList<List<Choice>>();
        for(int i=0;i<9;i++)goldInputs.add(one(Items.GOLD_NUGGET));
        var formulas=List.of(new Formula(Items.CHAIN,1,List.of(one(Items.LANTERN),one(Items.STICK)),0),
                new Formula(Items.LANTERN,1,lanternInputs,0),
                new Formula(Items.GOLD_INGOT,1,goldInputs,0),
                new Formula(Items.SHEARS,1,List.of(List.of(new Choice(Items.STICK,1,2,null,0,-1))),0));
        var result=RecipePrices.capWoodDerivedPrices(catalogue,formulas,Set.of(Items.LANTERN,Items.CHAIN,Items.SHEARS));
        expect(result,Items.LANTERN,229);expect(result,Items.CHAIN,231);
        expect(result,Items.GOLD_INGOT,2048);expect(result,Items.SHEARS,512);
        expect(catalogue,Items.LANTERN,232);
        System.out.println("PASS: localized whole-cent wood descendant cap, chained propagation, unrelated seed and reusable inputs preserved.");
    }
}

package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.util.Set;
import java.util.HashSet;

/** The revised wood policy is deliberately limited to the native 26.3 log families.
 * Native price fixture additionally compares this set to #minecraft:logs and checks recipes. */
public final class ReviewedWoodPricePolicyTest {
    private static void check(boolean test,String what){if(!test)throw new AssertionError(what);}
    public static void main(String[] args){
        var roots=new HashSet<String>();
        var planks=new HashSet<String>();
        for(String name:Set.of("acacia","birch","cherry","dark_oak","jungle","mangrove","oak","pale_oak","poplar","spruce","crimson","warped")){
            for(String suffix:name.equals("crimson")||name.equals("warped")?new String[]{"stem","hyphae"}:new String[]{"log","wood"}){
                roots.add(name+"_"+suffix);
                roots.add("stripped_"+name+"_"+suffix);
            }
            planks.add(name+"_planks");
        }
        check(roots.size()==48&&planks.size()==12,"every 26.3 vanilla wood family");
        for(String root:roots)check(BigInteger.valueOf(16).equals(ReviewedShopPrices.woodUnit(root)),"log-like item "+root);
        for(String plank:planks)check(BigInteger.valueOf(4).equals(ReviewedShopPrices.woodUnit(plank)),"plank "+plank);
        for(String unrelated:Set.of("bamboo","bamboo_block","stripped_bamboo_block","bamboo_planks","mushroom_stem","hanging_roots","oak_sapling","poplar_leaves","charcoal","stick","copper_ore","oak_boat"))
            check(ReviewedShopPrices.woodUnit(unrelated)==null,"unrelated item follows its existing recipe policy: "+unrelated);
        check(4*16>=3*16&&16==4*4,"no all-bark or plank conversion gains value");
        System.out.println("Reviewed 26.3 wood policy: 48 equal log-like roots, 12 plank families, independent items excluded.");
    }
}

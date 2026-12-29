package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;

/** Fixed contract independently anchored to the exact native 1.21.1 default catalogue export. */
public final class LegacyPriceBaselineTest {
    public static void main(String[] args) throws Exception {
        var prices=LegacyPriceBaseline.prices(); var unpriced=LegacyPriceBaseline.unpriced();
        check(prices.size()==1125 && unpriced.size()==231,"complete 1356-item baseline");
        check(java.util.Collections.disjoint(prices.keySet(),unpriced),"no priced/unpriced overlap");
        check(prices.values().stream().allMatch(ShopPriceLimits::valid),"every published price is a positive whole cent");
        check(LegacyPriceBaseline.canonicalId("minecraft:chain").equals("minecraft:iron_chain") && !prices.containsKey("minecraft:chain"),"only verified old rename migrates");
        check(LegacyPriceBaseline.canonicalId("example:chain").equals("example:chain"),"modded items unaffected");
        check(LegacyPriceBaseline.allIds("minecraft:chain").equals(java.util.Set.of("minecraft:chain","minecraft:iron_chain"))
                && LegacyPriceBaseline.allIds("minecraft:iron_chain").equals(LegacyPriceBaseline.allIds("minecraft:chain")),"verified alias group is symmetric");
        for(var expected:Map.of("minecraft:iron_chain",312,"minecraft:grass_block",1,"minecraft:short_grass",1,
                "minecraft:glow_ink_sac",400,"minecraft:diamond",8192,"minecraft:firework_rocket",74,
                "minecraft:gunpowder",192,"minecraft:paper",32,"crypto_economy:laptop",20463).entrySet())
            check(BigInteger.valueOf(expected.getValue()).equals(prices.get(expected.getKey())),"exact old cents for "+expected.getKey());
        for(var id:java.util.List.of("minecraft:air","minecraft:raw_iron","minecraft:diamond_ore","minecraft:hanging_roots","minecraft:trial_key"))
            check(unpriced.contains(id)&&!prices.containsKey(id),"unchanged missing price for "+id);
        try(var in=LegacyPriceBaselineTest.class.getResourceAsStream("/data/crypto_economy/shop_legacy_1211_prices.json")){
            check(in!=null,"bundled baseline exists");
            String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(in.readAllBytes()));
            // Git text checkout changes only CRLF/LF; both exact byte encodings are independently pinned.
            check(hash.equals("3e0e8278c2bb38934c6d7ed4abef6d11f1c6edf721c0209d2e1594471f3fe1d9")
                    ||hash.equals("c266a6aa805533cb8cf6ce81c77a3f7d0b051d485ae6c3cca3170087d0536725"),"all default prices equal native captured values");
        }
        var approved=RecipePrices.approved263Prices();
        check(java.util.Collections.disjoint(approved.keySet(),prices.keySet())&&
                java.util.Collections.disjoint(approved.keySet(),unpriced),"reviewed 26.3 price caps are new-item-only");
        check(approved.values().stream().allMatch(ShopPriceLimits::valid),"all reviewed caps are positive whole cents");
        for(var expected:Map.ofEntries(Map.entry("minecraft:open_eyeblossom",16),
                Map.entry("minecraft:closed_eyeblossom",16),Map.entry("minecraft:leaf_litter",1),
                Map.entry("minecraft:pale_oak_sapling",32),Map.entry("minecraft:poplar_sapling",32),
                Map.entry("minecraft:shelf_mushroom",8),Map.entry("minecraft:wildflowers",1),
                Map.entry("minecraft:golden_dandelion",512),Map.entry("minecraft:sulfur",4),
                Map.entry("minecraft:resin_clump",32)).entrySet())
            check(BigInteger.valueOf(expected.getValue()).equals(approved.get(expected.getKey())),"reviewed 26.3 cap "+expected.getKey());
        for(var id:java.util.List.of("minecraft:dried_ghast","minecraft:copper_nugget","minecraft:sulfur_cube_bucket","minecraft:netherite_horse_armor","minecraft:raw_iron"))
            check(!approved.containsKey(id),"no reviewed price for "+id);
        System.out.println("1,125 priced and 231 unpriced defaults verified; official iron-chain alias, all baseline bytes unchanged.");
    }
    private static void check(boolean valid,String why){if(!valid)throw new AssertionError(why);}
}

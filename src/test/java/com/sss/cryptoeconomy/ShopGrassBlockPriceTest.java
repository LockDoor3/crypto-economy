package com.sss.cryptoeconomy;

import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.math.BigInteger;

/** Regression for the grass-block seed price, distinct from the grass plant. */
public final class ShopGrassBlockPriceTest {
    public static void main(String[] args) throws Exception {
        try (var stream = ShopGrassBlockPriceTest.class.getResourceAsStream("/data/crypto_economy/shop_seed_prices.json")) {
            if (stream == null) throw new AssertionError("Missing production price seeds");
            var seeds = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            for (String id : new String[]{"minecraft:grass_block", "minecraft:grass", "minecraft:dirt"}) {
                if (!seeds.has(id) || !BigInteger.ONE.equals(seeds.get(id).getAsBigInteger()))
                    throw new AssertionError(id + " must cost exactly one USDT cent");
            }
            if (seeds.has("minecraft:short_grass") && !BigInteger.ONE.equals(seeds.get("minecraft:short_grass").getAsBigInteger()))
                throw new AssertionError("Short grass price changed");
        }
        if (ShopPriceEligibility.unpricedVanillaItem(net.minecraft.resources.ResourceLocation.tryParse("minecraft:grass_block")))
            throw new AssertionError("Grass block must stay eligible for pricing");
        System.out.println("Grass block seed: 0.01 USDT; grass and dirt unchanged.");
    }
}

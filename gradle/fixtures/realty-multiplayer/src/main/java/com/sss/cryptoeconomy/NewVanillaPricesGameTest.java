package com.sss.cryptoeconomy;

import java.math.BigInteger;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Actual native 1.21.1 registry + server recipes + shop catalogue, not a seed-file-only check. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public class NewVanillaPricesGameTest {
    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.withDefaultNamespace(id))
                .orElseThrow(() -> new AssertionError("Missing vanilla registry entry " + id));
    }

    private static void checkPrice(GameTestHelper h, String id, long cents) {
        var server = h.getLevel().getServer();
        var item = item(id);
        var expected = BigInteger.valueOf(cents);
        var actual = RecipePrices.unitPrices(server).get(item);
        if (ShopPriceEligibility.unpricedItem(item)) {
            h.assertTrue(actual == null && LaptopCatalog.shopOffer(server, new ItemStack(item)) == null,
                    id + " policy exclusion must override imported value");
            h.assertTrue(false, id + " is explicitly excluded by shop price policy; imported price omitted");
        }
        h.assertTrue(expected.equals(actual), id + " native recipe price expected " + expected + " got " + actual);
        var offer = LaptopCatalog.shopOffer(server, new ItemStack(item));
        h.assertTrue(offer != null && offer.stack().getItem() == item && offer.stack().getCount() == 1
                && expected.equals(offer.cents()), id + " native shop offer expected " + expected + " got " + offer);
    }

    private static void checkUnpriced(GameTestHelper h, String id) {
        var server = h.getLevel().getServer();
        var item = item(id);
        h.assertTrue(RecipePrices.unitPrices(server).get(item) == null, id + " must have no recipe price");
        h.assertTrue(LaptopCatalog.shopOffer(server, new ItemStack(item)) == null, id + " must not have a shop offer");
    }

    @GameTest(template="empty",batch="shop_new_vanilla_prices",timeoutTicks=300)
    public static void actualNewVanillaPrices(GameTestHelper h) {
        checkPrice(h, "armadillo_scute", 48);
        checkPrice(h, "bolt_armor_trim_smithing_template", 10176);
        checkPrice(h, "breeze_rod", 2304);
        checkPrice(h, "chiseled_copper", 288);
        checkPrice(h, "chiseled_tuff", 4);
        checkPrice(h, "chiseled_tuff_bricks", 4);
        checkPrice(h, "copper_bulb", 1264);
        checkPrice(h, "copper_door", 256);
        checkPrice(h, "copper_grate", 288);
        checkPrice(h, "copper_trapdoor", 384);
        checkPrice(h, "crafter", 1511);
        checkPrice(h, "exposed_chiseled_copper", 288);
        checkPrice(h, "exposed_copper_bulb", 1264);
        checkPrice(h, "exposed_copper_door", 256);
        checkPrice(h, "exposed_copper_grate", 288);
        checkPrice(h, "exposed_copper_trapdoor", 384);
        checkPrice(h, "flow_armor_trim_smithing_template", 30528);
        checkPrice(h, "flow_banner_pattern", 20480);
        checkPrice(h, "flow_pottery_sherd", 216);
        checkPrice(h, "guster_banner_pattern", 12224);
        checkPrice(h, "guster_pottery_sherd", 216);
        checkPrice(h, "heavy_core", 40960);
        checkPrice(h, "mace", 43264);
        checkPrice(h, "music_disc_creator", 40960);
        checkPrice(h, "music_disc_creator_music_box", 8192);
        checkPrice(h, "music_disc_precipice", 12224);
        checkPrice(h, "oxidized_chiseled_copper", 288);
        checkPrice(h, "oxidized_copper_bulb", 1264);
        checkPrice(h, "oxidized_copper_door", 256);
        checkPrice(h, "oxidized_copper_grate", 288);
        checkPrice(h, "oxidized_copper_trapdoor", 384);
        checkPrice(h, "polished_tuff", 4);
        checkPrice(h, "polished_tuff_slab", 2);
        checkPrice(h, "polished_tuff_stairs", 4);
        checkPrice(h, "polished_tuff_wall", 4);
        checkPrice(h, "scrape_pottery_sherd", 216);
        checkPrice(h, "short_grass", 1);
        checkPrice(h, "tuff_brick_slab", 2);
        checkPrice(h, "tuff_brick_stairs", 4);
        checkPrice(h, "tuff_brick_wall", 4);
        checkPrice(h, "tuff_bricks", 4);
        checkPrice(h, "tuff_slab", 2);
        checkPrice(h, "tuff_stairs", 4);
        checkPrice(h, "tuff_wall", 4);
        checkPrice(h, "turtle_scute", 96);
        checkPrice(h, "waxed_chiseled_copper", 292);
        checkPrice(h, "waxed_copper_bulb", 1276);
        checkPrice(h, "waxed_copper_door", 272);
        checkPrice(h, "waxed_copper_grate", 292);
        checkPrice(h, "waxed_copper_trapdoor", 400);
        checkPrice(h, "waxed_exposed_chiseled_copper", 292);
        checkPrice(h, "waxed_exposed_copper_bulb", 1276);
        checkPrice(h, "waxed_exposed_copper_door", 272);
        checkPrice(h, "waxed_exposed_copper_grate", 292);
        checkPrice(h, "waxed_exposed_copper_trapdoor", 400);
        checkPrice(h, "waxed_oxidized_chiseled_copper", 292);
        checkPrice(h, "waxed_oxidized_copper_bulb", 1276);
        checkPrice(h, "waxed_oxidized_copper_door", 272);
        checkPrice(h, "waxed_oxidized_copper_grate", 292);
        checkPrice(h, "waxed_oxidized_copper_trapdoor", 400);
        checkPrice(h, "waxed_weathered_chiseled_copper", 292);
        checkPrice(h, "waxed_weathered_copper_bulb", 1276);
        checkPrice(h, "waxed_weathered_copper_door", 272);
        checkPrice(h, "waxed_weathered_copper_grate", 292);
        checkPrice(h, "waxed_weathered_copper_trapdoor", 400);
        checkPrice(h, "weathered_chiseled_copper", 288);
        checkPrice(h, "weathered_copper_bulb", 1264);
        checkPrice(h, "weathered_copper_door", 256);
        checkPrice(h, "weathered_copper_grate", 288);
        checkPrice(h, "weathered_copper_trapdoor", 384);
        checkPrice(h, "wind_charge", 576);
        checkPrice(h, "wolf_armor", 288);
        checkUnpriced(h, "armadillo_spawn_egg");
        checkUnpriced(h, "bogged_spawn_egg");
        checkUnpriced(h, "breeze_spawn_egg");
        checkUnpriced(h, "ominous_bottle");
        checkUnpriced(h, "ominous_trial_key");
        checkUnpriced(h, "trial_key");
        checkUnpriced(h, "trial_spawner");
        checkUnpriced(h, "vault");
        // Pre-port exact historical seed prices, independent of changed 1.21.1 imports.
        checkPrice(h, "stone", 1);
        checkPrice(h, "dirt", 1);
        checkPrice(h, "blaze_rod", 1536);
        checkPrice(h, "apple", 128);
        checkUnpriced(h, "diamond_ore");
        checkUnpriced(h, "raw_iron");
        h.succeed();
    }
}

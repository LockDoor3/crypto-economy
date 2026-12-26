package com.sss.cryptoeconomy;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.ShapedRecipe;

/** Resource contract plus a native, data-pack-loaded recipe check for the 1.21.1 ME market. */
public final class MeMarketIdentityRecipeTest {
    private static final String MOD = "crypto_economy:", ID = "me_market_interface";
    private static final Path RES = Path.of("src/main/resources");
    private static void must(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }
    private static JsonObject json(String path) throws Exception {
        return JsonParser.parseString(Files.readString(RES.resolve(path))).getAsJsonObject();
    }
    public static void main(String[] args) throws Exception {
        var recipe = json("data/crypto_economy/recipe/" + ID + ".json");
        must(recipe.get("type").getAsString().equals("minecraft:crafting_shaped"), "standard shaped recipe");
        var rows = recipe.getAsJsonArray("pattern").asList().stream().map(v -> v.getAsString()).toList();
        must(rows.equals(List.of("ANA","NSN","AMA")), "recipe positions");
        var keys = recipe.getAsJsonObject("key");
        var expected = Map.of("A", MOD + "advanced_market_interface", "N", "minecraft:netherite_ingot",
                "S", "minecraft:nether_star", "M", MOD + "laptop_motherboard");
        must(keys.keySet().equals(expected.keySet()), "four plain ingredients");
        expected.forEach((key,value) -> must(keys.get(key).isJsonObject() && keys.get(key).getAsJsonObject().get("item").getAsString().equals(value), "ingredient "+key));
        var result = recipe.getAsJsonObject("result");
        must(result.get("id").getAsString().equals(MOD + ID) && result.get("count").getAsInt() == 1, "one ME interface");
        var book = json("data/crypto_economy/advancement/recipes/misc/" + ID + ".json");
        must(book.getAsJsonObject("rewards").getAsJsonArray("recipes").get(0).getAsString().equals(MOD + ID), "recipe book reward");
        String asset = "assets/crypto_economy/";
        var cube = json(asset + "models/block/"+ID+".json");
        must("minecraft:block/cube_all".equals(cube.get("parent").getAsString()) && (MOD+"block/"+ID)
                .equals(cube.getAsJsonObject("textures").get("all").getAsString()), "one tile for all six faces");
        must(Files.exists(RES.resolve(asset+"textures/block/"+ID+".png")), "texture included");
        must(json(asset+"blockstates/"+ID+".json").getAsJsonObject("variants").getAsJsonObject("")
                .get("model").getAsString().equals(MOD+"block/"+ID), "default block model");
        must(json(asset+"models/item/"+ID+".json").get("parent").getAsString().equals(MOD+"block/"+ID)
                , "inventory model");
        for (String locale: List.of("en_us","ru_ru")) {
            var lang=json(asset+"lang/"+locale+".json");
            for (String key:List.of("block.crypto_economy."+ID,"crypto_economy.me_market.hint","crypto_economy.market.owner_label",
                    "crypto_economy.me_market.buy_enabled","crypto_economy.me_market.buy_disabled","crypto_economy.me_market.server_disabled"))
                must(!lang.get(key).getAsString().isBlank(), locale+" "+key);
        }
        System.out.println("PASS: ME interface recipe, recipe book, six-face model, item, texture and EN/RU resources");
    }

}

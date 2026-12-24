package com.sss.mining;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/** A 26.3 item cannot resolve faces from multiple atlases. Maintain one atlas without copying art. */
public final class MiningAssetAtlasTest {
    private static JsonObject read(Path path) throws IOException {
        return JsonParser.parseString(Files.readString(path)).getAsJsonObject();
    }
    private static void check(boolean passed, String message) { if (!passed) throw new AssertionError(message); }
    public static void main(String[] args) throws IOException {
        Path assets=Path.of("src/main/resources/assets");
        Path mod=assets.resolve("crypto_economy");
        var sources=read(assets.resolve("minecraft/atlases/blocks.json")).getAsJsonArray("sources");
        Map<String,String> aliases=new HashMap<>();
        for(var source:sources){
            var object=source.getAsJsonObject();
            check("minecraft:single".equals(object.get("type").getAsString()),"Unexpected source type");
            check(aliases.put(object.get("sprite").getAsString(),object.get("resource").getAsString())==null,"Duplicate atlas sprite");
        }
        var model=read(mod.resolve("models/item/gpu_module_170hx.json"));
        var textures=model.getAsJsonObject("textures");
        for(var entry:textures.entrySet()){
            String sprite=entry.getValue().getAsString();
            check(sprite.startsWith("crypto_economy:block/"),"GPU module material crosses atlases: "+sprite);
            String resource=aliases.getOrDefault(sprite,sprite);
            check(Files.isRegularFile(mod.resolve("textures/"+resource.substring("crypto_economy:".length())+".png")),"Missing source PNG "+resource);
        }
        for(String suffix:new String[]{"gpu_module_170hx","gpu_module_170hx_top"})
            check(("crypto_economy:item/"+suffix).equals(aliases.get("crypto_economy:block/mining_gpu/"+suffix)),"Original artwork must remain the alias source");
        for(String state:new String[]{"off","on"}){
            String suffix="gpu_module_170hx_mounted_"+state;
            check(("crypto_economy:item/"+suffix).equals(aliases.get("crypto_economy:block/mining_gpu/"+suffix)),"Mounted state alias changed");
            String modelName="off".equals(state)?"gpu_module_170hx_mounted":suffix;
            var mounted=read(mod.resolve("models/item/"+modelName+".json"));
            check(("crypto_economy:item/"+suffix).equals(mounted.getAsJsonObject("textures").get("layer0").getAsString()),"Mounted state artwork changed");
        }
        var item=read(mod.resolve("items/gpu_module_170hx.json")).getAsJsonObject("model");
        check("crypto_economy:item/gpu_module_170hx".equals(item.get("model").getAsString()),"Item model definition changed");
        System.out.println("GPU module single-atlas material set, original textures and both mounted states verified.");
    }
}

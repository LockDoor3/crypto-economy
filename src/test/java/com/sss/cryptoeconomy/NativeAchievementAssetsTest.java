package com.sss.cryptoeconomy;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import javax.imageio.ImageIO;

/** Check the entire native-display chain and exact straight-alpha tier tints (not just JSON keys). */
public final class NativeAchievementAssetsTest {
    private static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static JsonObject json(Path p)throws IOException{return JsonParser.parseString(Files.readString(p)).getAsJsonObject();}
    public static void main(String[] args)throws Exception{
        var res=Path.of("src/main/resources");var asset=res.resolve("assets/crypto_economy");
        var data=res.resolve("data/crypto_economy");
        var modern=data.resolve("advancement/achievement");
        boolean components=Files.exists(modern);var tree=components?modern:data.resolve("advancements/achievement");
        var categories=List.of("general","realty","shop","mining","exchange","gambling");
        var tiers=List.of("copper","iron","gold","diamond","netherite");
        int[] tints={0xc78a60,0xc9d0d5,0xffd063,0x65dbe7,0xb788e6};
        JsonObject base=json(asset.resolve("models/item/raw_silicon.json"));
        var overrides=base.remove("overrides").getAsJsonArray();
        must(overrides.size()==31,"30 custom models followed by ordinary item");
        must(base.equals(json(asset.resolve("models/item/achievement/raw_silicon_default.json"))),"unaltered regular item");
        must(overrides.get(30).getAsJsonObject().getAsJsonObject("predicate").get("custom_model_data").getAsInt()==23130,"regular model restored");
        var root=json(tree.resolve("root.json"));
        must(root.getAsJsonObject("criteria").getAsJsonObject("crafted").get("trigger").getAsString().equals("minecraft:recipe_crafted"),"craft criterion");
        must(root.getAsJsonObject("criteria").getAsJsonObject("crafted").getAsJsonObject("conditions").get("recipe_id").getAsString().equals("crypto_economy:laptop"),"actual recipe id");
        int pixels=0;
        for(int ci=0;ci<categories.size();ci++){
            var c=categories.get(ci);var glyph=switch(c){case "general"->"wallet";case "mining"->"mining_payouts";default->c;};
            var input=ImageIO.read(asset.resolve("textures/gui/achievement_icons/"+glyph+".png").toFile());
            for(int ti=0;ti<tiers.size();ti++){
                var t=tiers.get(ti);var doc=json(tree.resolve(c+"/"+t+".json"));var display=doc.getAsJsonObject("display");var icon=display.getAsJsonObject("icon");
                int key=23100+5*ci+ti;
                must(icon.get(components?"id":"item").getAsString().equals("crypto_economy:raw_silicon"),"native carrier");
                must(components?icon.getAsJsonObject("components").get("minecraft:custom_model_data").getAsInt()==key:icon.get("nbt").getAsString().equals("{CustomModelData:"+key+"}"),"native model payload");
                var o=overrides.get(5*ci+ti).getAsJsonObject();must(o.getAsJsonObject("predicate").get("custom_model_data").getAsInt()==key,"registered override");
                var model=o.get("model").getAsString().replace("crypto_economy:","");
                var sprite=json(asset.resolve("models/"+model+".json")).getAsJsonObject("textures").get("layer0").getAsString().replace("crypto_economy:","");
                BufferedImage output=ImageIO.read(asset.resolve("textures/"+sprite+".png").toFile());
                must(input.getWidth()==output.getWidth()&&input.getHeight()==output.getHeight(),"full-resolution category glyph");
                int[] src=input.getRGB(0,0,input.getWidth(),input.getHeight(),null,0,input.getWidth());
                int[] dst=output.getRGB(0,0,output.getWidth(),output.getHeight(),null,0,output.getWidth());
                for(int i=0;i<src.length;i++){
                    int source=src[i],want=source&0xff000000;
                    for(int shift=0;shift<=16;shift+=8)want|=(((source>>>shift&255)*(tints[ti]>>>shift&255))/255)<<shift;
                    must(dst[i]==want,"tint or alpha mismatch at "+c+"/"+t+":"+i);
                }
                pixels+=src.length;
            }
        }
        System.out.println("NativeAchievementAssetsTest PASS: 30 JSON-model-texture chains, "+pixels+" colored/alpha pixels");
    }
}

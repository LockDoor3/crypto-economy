package com.sss.cryptoeconomy;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.payload.RecipeContentPayload;

/** Actual loaded datapack recipe objects must encode on NeoForge's recipe_content sync. */
public final class RecipeContentSyncTest {
    private static void must(boolean condition,String reason){if(!condition)throw new AssertionError(reason);}
    public static void nativeRun(MinecraftServer server){
        var manager=server.getRecipeManager();
        for(String path:List.of("gpu_module_170hx","laptop_dye")){
            var key=ResourceKey.create(Registries.RECIPE,Identifier.fromNamespaceAndPath(CryptoEconomy.ID,path));
            var holder=manager.byKey(key).orElseThrow();
            var original=holder.value();var codec=original.getSerializer().codec();
            var first=codec.codec().parse(JsonOps.INSTANCE,new JsonObject()).getOrThrow();
            var second=codec.codec().parse(JsonOps.INSTANCE,new JsonObject()).getOrThrow();
            must(first!=second,"Datapack must be able to create distinct recipe instances: "+path);
            for(var item:List.of(original,first,second)){
                var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),server.registryAccess(),ConnectionType.NEOFORGE);
                try{
                    Recipe.STREAM_CODEC.encode(buf,item);var decoded=Recipe.STREAM_CODEC.decode(buf);
                    must(decoded.getSerializer()==original.getSerializer()&&decoded.getClass()==original.getClass(),"Native recipe stream round trip: "+path);
                    must(buf.readableBytes()==0,"Unexpected trailing recipe bytes: "+path);
                }finally{buf.release();}
            }
        }
        var payload=RecipeContentPayload.create(List.of(RecipeType.CRAFTING),manager.recipeMap());
        must(payload.recipes().stream().anyMatch(h->h.id().identifier().toString().equals("crypto_economy:gpu_module_170hx")),"Cassette appears in actual crafting payload");
        must(payload.recipes().stream().anyMatch(h->h.id().identifier().toString().equals("crypto_economy:laptop_dye")),"Laptop dye appears in actual crafting payload");
        var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),server.registryAccess(),ConnectionType.NEOFORGE);
        try{
            RecipeContentPayload.STREAM_CODEC.encode(buf,payload);int bytes=buf.readableBytes();
            var result=RecipeContentPayload.STREAM_CODEC.decode(buf);
            must(result.recipes().size()==payload.recipes().size()&&result.recipeTypes().equals(payload.recipeTypes())&&buf.readableBytes()==0,"Complete native recipe_content payload round trip");
            for(int i=0;i<result.recipes().size();i++)must(result.recipes().get(i).id().equals(payload.recipes().get(i).id()),"Recipe id/order changed");
            System.out.println("PASS: "+payload.recipes().size()+" actual crafting recipes, "+bytes+" recipe_content bytes, both custom serializers accept three distinct instances");
        }finally{buf.release();}
    }
}

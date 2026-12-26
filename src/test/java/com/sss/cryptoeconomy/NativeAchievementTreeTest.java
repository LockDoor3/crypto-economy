package com.sss.cryptoeconomy;

import com.mojang.authlib.GameProfile;
import com.sss.cryptoeconomy.achievement.AchievementRules;
import java.util.*;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.advancements.AdvancementVisibilityEvaluator;
import net.minecraft.stats.Stats;
import net.minecraft.server.level.ClientInformation;

/** Isolated native 26.3 server fixture. Never operates on a real player's data. */
public final class NativeAchievementTreeTest {
    private static Identifier id(String path){return Identifier.fromNamespaceAndPath("crypto_economy",path);}
    private static void must(boolean condition,String name){if(!condition)throw new AssertionError(name);}
    private static boolean done(ServerPlayer p,AdvancementHolder a){return p.getAdvancements().getOrStartProgress(a).isDone();}
    private static ServerPlayer player(MinecraftServer server,String name){
        return new ServerPlayer(server,server.overworld(),new GameProfile(UUID.randomUUID(),name),ClientInformation.createDefault());
    }
    public static void nativeRun(MinecraftServer server)throws Exception{
        if(!Boolean.getBoolean("crypto.economy.nativeTreeFixture"))throw new IllegalStateException("Isolated test only");
        var mgr=server.getAdvancements();
        var root=mgr.get(id("achievement/root"));
        must(root!=null&&root.value().parent().isEmpty(),"laptop root");
        var rootNode=mgr.tree().get(root);
        int branchCount=0;for(var child:rootNode.children())branchCount++;
        must(branchCount==6,"six branches");
        int[] colors={0xc78a60,0xc9d0d5,0xffd063,0x65dbe7,0xb788e6};
        Set<String> combinations=new HashSet<>();
        for(var category:AchievementRules.Category.values()){
            String c=category.name().toLowerCase(Locale.ROOT);var parent=rootNode;
            for(var tier:AchievementRules.Tier.values()){
                String t=tier.name().toLowerCase(Locale.ROOT);var node=mgr.tree().get(id("achievement/"+c+"/"+t));
                must(node!=null&&node.parent()==parent,"previous tier "+c+"/"+t);parent=node;
                var icon=node.advancement().display().orElseThrow().icon().create();
                var model=icon.get(DataComponents.ITEM_MODEL);
                var color=icon.get(DataComponents.CUSTOM_MODEL_DATA).getColor(0);
                must(model.equals(id("achievement/"+c))&&(color&0xffffff)==colors[tier.ordinal()],"native icon "+c+"/"+t);
                must(combinations.add(model+"/"+color),"distinct native icon");
            }
        }
        must(combinations.size()==30,"30 different category+tier icons");
        var newPlayer=player(server,"TreeCraftFixture");
        var oldPlayer=player(server,"OldCraftFixture");
        var creative=player(server,"CreativeFixture");
        var m=AchievementProgress.class.getDeclaredMethod("store",MinecraftServer.class);m.setAccessible(true);
        var store=m.invoke(null,server);var history=store.getClass().getDeclaredMethod("checkHistoricalCraft",ServerPlayer.class);history.setAccessible(true);
        var nativeSync=AchievementProgress.class.getDeclaredMethod("nativeAchievements",ServerPlayer.class,int.class);nativeSync.setAccessible(true);
        creative.getInventory().add(CryptoEconomy.LAPTOP.get().getDefaultInstance());
        history.invoke(store,creative);nativeSync.invoke(null,creative,(1<<30)-1);
        must(!done(creative,root),"a laptop in inventory or granted tiers cannot stand in for crafting");
        var stat=Stats.ITEM_CRAFTED.get(CryptoEconomy.LAPTOP.get());
        oldPlayer.getStats().setValue(oldPlayer,stat,1);
        history.invoke(store,oldPlayer);must(done(oldPlayer,root),"prior real craft stat restores laptop root");
        oldPlayer.getAdvancements().revoke(root,"crafted");history.invoke(store,oldPlayer);
        must(!done(oldPlayer,root),"migration only runs once");
        creative.getStats().setValue(creative,stat,1);
        var save=store.getClass().getDeclaredMethod("save");save.setAccessible(true);
        var saved=(net.minecraft.nbt.CompoundTag)save.invoke(store);
        var ctor=store.getClass().getDeclaredConstructor(net.minecraft.nbt.CompoundTag.class);ctor.setAccessible(true);
        history.invoke(ctor.newInstance(saved),creative);
        must(!done(creative,root),"migration fingerprint survives restart");
        history.invoke(store,newPlayer);must(!done(newPlayer,root),"fresh root locked");
        var recipes=server.getRecipeManager();
        var unrelated=recipes.byKey(ResourceKey.create(Registries.RECIPE,id("laptop_keyboard"))).orElseThrow();
        newPlayer.triggerRecipeCrafted(unrelated,List.of());must(!done(newPlayer,root),"other recipe ignored");
        var laptop=recipes.byKey(ResourceKey.create(Registries.RECIPE,id("laptop"))).orElseThrow();
        newPlayer.triggerRecipeCrafted(laptop,List.of());must(done(newPlayer,root),"real recipe/trigger grants laptop root");
        Set<Identifier> revealed=new HashSet<>();
        AdvancementVisibilityEvaluator.evaluateVisibility(rootNode,n->done(newPlayer,n.holder()),(n,visible)->{if(visible)revealed.add(n.holder().id());});
        must(revealed.size()==13,"fresh tab shows six copper and six iron previews, never synthetic awards");
        var grant=store.getClass().getDeclaredMethod("grant",UUID.class,AchievementRules.Category.class,AchievementRules.Tier.class);
        grant.setAccessible(true);grant.invoke(store,creative.getUUID(),AchievementRules.Category.MINING,AchievementRules.Tier.DIAMOND);
        var miningDiamond=mgr.get(id("achievement/mining/diamond"));
        must(!done(creative,miningDiamond),"economic progress stays off the vanilla tree before crafting");
        creative.triggerRecipeCrafted(laptop,List.of());
        must(done(creative,miningDiamond),"existing tier synchronized in the same native craft event");
        int copper=AchievementRules.Category.EXCHANGE.ordinal()*5;
        int prefix=AchievementRules.sequentialMask((3<<copper)|(1<<(copper+4)));
        nativeSync.invoke(null,newPlayer,prefix);
        for(var tier:AchievementRules.Tier.values()){
            var a=mgr.get(id("achievement/exchange/"+tier.name().toLowerCase(Locale.ROOT)));
            must(done(newPlayer,a)==(tier.ordinal()<2),"authoritative prefix only: "+tier.name());
        }
    }
}

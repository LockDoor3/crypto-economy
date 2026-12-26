package com.sss.cryptoeconomy;

import com.mojang.authlib.GameProfile;
import com.sss.cryptoeconomy.achievement.AchievementRules;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.*;

/** Resolves shipping JSON, icons and recipe triggers in the actual game registry, not a JSON mock. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public final class NativeAchievementTreeGameTest {
    private static ResourceLocation id(String key){return ResourceLocation.fromNamespaceAndPath("crypto_economy",key);}
    private static boolean done(ServerPlayer player,AdvancementHolder a){return player.getAdvancements().getOrStartProgress(a).isDone();}
    @GameTest(template="empty",batch="achievement_core",timeoutTicks=300)
    public static void verifyNativeAchievementTree(GameTestHelper h)throws Exception{
        var server=h.getLevel().getServer();var mgr=server.getAdvancements();
        var root=mgr.get(id("achievement/root"));
        h.assertTrue(root!=null,"laptop root decoded");
        var rootDisplay=root.value().display().orElseThrow();
        h.assertTrue(rootDisplay.getIcon().is(CryptoEconomy.LAPTOP.get())&&rootDisplay.shouldShowToast()&&rootDisplay.shouldAnnounceChat(),"real laptop root icon + toast/chat");
        var rootNode=mgr.tree().get(root);int branches=0;for(var child:rootNode.children())branches++;
        h.assertTrue(branches==6,"six branches");
        for(var c:AchievementRules.Category.values()){
            var parent=rootNode;
            for(var t:AchievementRules.Tier.values()){
                var node=mgr.tree().get(id("achievement/"+c.name().toLowerCase(Locale.ROOT)+"/"+t.name().toLowerCase(Locale.ROOT)));
                h.assertTrue(node!=null&&node.parent()==parent,"previous tier of "+c+"/"+t);parent=node;
                var display=node.advancement().display().orElseThrow();var icon=display.getIcon();
                h.assertTrue(display.shouldShowToast()&&display.shouldAnnounceChat(),"toast/chat on "+c+"/"+t);
                h.assertTrue(id("raw_silicon").equals(BuiltInRegistries.ITEM.getKey(icon.getItem()))&&icon.get(net.minecraft.core.component.DataComponents.CUSTOM_MODEL_DATA).value()==23100+c.ordinal()*5+t.ordinal(),"unique native model "+c+"/"+t);
            }
        }
        var fresh=new ServerPlayer(server,h.getLevel(),new GameProfile(UUID.randomUUID(),"CraftFixture"),net.minecraft.server.level.ClientInformation.createDefault());
        var veteran=new ServerPlayer(server,h.getLevel(),new GameProfile(UUID.randomUUID(),"OldCraftFixture"),net.minecraft.server.level.ClientInformation.createDefault());
        var storeMethod=AchievementProgress.class.getDeclaredMethod("store",net.minecraft.server.MinecraftServer.class);
        storeMethod.setAccessible(true);var store=storeMethod.invoke(null,server);
        var check=store.getClass().getDeclaredMethod("checkHistoricalCraft",ServerPlayer.class);check.setAccessible(true);
        var grant=store.getClass().getDeclaredMethod("grant",UUID.class,AchievementRules.Category.class,AchievementRules.Tier.class);grant.setAccessible(true);
        fresh.getInventory().add(CryptoEconomy.LAPTOP.get().getDefaultInstance());check.invoke(store,fresh);
        grant.invoke(store,fresh.getUUID(),AchievementRules.Category.MINING,AchievementRules.Tier.DIAMOND);
        var refresh=AchievementProgress.class.getDeclaredMethod("nativeAchievements",ServerPlayer.class,int.class);refresh.setAccessible(true);
        int minedMask=15<<(AchievementRules.Category.MINING.ordinal()*5);
        var diamond=mgr.get(id("achievement/mining/diamond"));refresh.invoke(null,fresh,minedMask);
        h.assertTrue(!done(fresh,root)&&!done(fresh,diamond),"neither inventory nor admin grant may fabricate crafting");
        veteran.getStats().setValue(veteran,Stats.ITEM_CRAFTED.get(CryptoEconomy.LAPTOP.get()),1);
        check.invoke(store,veteran);h.assertTrue(done(veteran,root),"saved actual crafting statistic recognized");
        veteran.getAdvancements().revoke(root,"crafted");check.invoke(store,veteran);
        h.assertTrue(!done(veteran,root),"history migration does not run twice");
        var other=server.getRecipeManager().byKey(id("laptop_keyboard")).orElseThrow();
        fresh.triggerRecipeCrafted(other,List.of());h.assertTrue(!done(fresh,root),"different recipe cannot grant");
        fresh.triggerRecipeCrafted(server.getRecipeManager().byKey(id("laptop")).orElseThrow(),List.of());
        h.assertTrue(done(fresh,root)&&done(fresh,diamond),"actual laptop recipe immediately reveals server-earned tiers");
        var netherite=mgr.get(id("achievement/mining/netherite"));
        h.assertTrue(!done(fresh,netherite),"locked next tier not granted");
        fresh.getAdvancements().award(netherite,"earned");refresh.invoke(null,fresh,minedMask);
        h.assertTrue(!done(fresh,netherite)&&done(fresh,diamond),"stale native tier revoked without harming earned tiers");
        h.succeed();
    }
}

package com.sss.cryptoeconomy;

import com.mojang.authlib.GameProfile;
import com.sss.cryptoeconomy.achievement.AchievementRules;
import net.minecraft.advancements.Advancement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import java.util.*;
import java.math.BigInteger;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;

/** Resolves shipping JSON, icons and recipe triggers in the actual game registry, not a JSON mock. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public final class NativeAchievementTreeGameTest {
    private static ResourceLocation id(String key){return new ResourceLocation("crypto_economy",key);}
    private static boolean done(ServerPlayer player,Advancement a){return player.getAdvancements().getOrStartProgress(a).isDone();}
    @GameTest(template="empty",batch="achievement_core",timeoutTicks=300)
    public static void verifyNativeAchievementTree(GameTestHelper h)throws Exception{
        var server=h.getLevel().getServer();var mgr=server.getAdvancements();
        var root=mgr.getAdvancement(id("achievement/root"));
        h.assertTrue(root!=null,"laptop root decoded");
        var rootDisplay=root.getDisplay();
        h.assertTrue(rootDisplay.getIcon().is(CryptoEconomy.LAPTOP.get())&&rootDisplay.shouldShowToast()&&rootDisplay.shouldAnnounceChat(),"real laptop root icon + toast/chat");
        var rootNode=root;int branches=0;for(var child:rootNode.getChildren())branches++;
        h.assertTrue(branches==6,"six branches");
        for(var c:AchievementRules.Category.values()){
            var parent=rootNode;
            for(var t:AchievementRules.Tier.values()){
                var node=mgr.getAdvancement(id("achievement/"+c.name().toLowerCase(Locale.ROOT)+"/"+t.name().toLowerCase(Locale.ROOT)));
                h.assertTrue(node!=null&&node.getParent()==parent,"previous tier of "+c+"/"+t);parent=node;
                var display=node.getDisplay();var icon=display.getIcon();
                h.assertTrue(display.shouldShowToast()&&display.shouldAnnounceChat(),"toast/chat on "+c+"/"+t);
                h.assertTrue(id("raw_silicon").equals(BuiltInRegistries.ITEM.getKey(icon.getItem()))&&icon.getOrCreateTag().getInt("CustomModelData")==23100+c.ordinal()*5+t.ordinal(),"unique native model "+c+"/"+t);
            }
        }
        var fresh=new ServerPlayer(server,h.getLevel(),new GameProfile(UUID.randomUUID(),"CraftFixture"));
        var veteran=new ServerPlayer(server,h.getLevel(),new GameProfile(UUID.randomUUID(),"OldCraftFixture"));
        var storeMethod=AchievementProgress.class.getDeclaredMethod("store",net.minecraft.server.MinecraftServer.class);
        storeMethod.setAccessible(true);var store=storeMethod.invoke(null,server);
        var check=store.getClass().getDeclaredMethod("checkHistoricalCraft",ServerPlayer.class);check.setAccessible(true);
        var grant=store.getClass().getDeclaredMethod("grant",UUID.class,AchievementRules.Category.class,AchievementRules.Tier.class);grant.setAccessible(true);
        fresh.getInventory().add(CryptoEconomy.LAPTOP.get().getDefaultInstance());check.invoke(store,fresh);
        grant.invoke(store,fresh.getUUID(),AchievementRules.Category.MINING,AchievementRules.Tier.DIAMOND);
        var refresh=AchievementProgress.class.getDeclaredMethod("nativeAchievements",ServerPlayer.class,int.class);refresh.setAccessible(true);
        int minedMask=15<<(AchievementRules.Category.MINING.ordinal()*5);
        var diamond=mgr.getAdvancement(id("achievement/mining/diamond"));refresh.invoke(null,fresh,minedMask);
        h.assertTrue(!done(fresh,root)&&!done(fresh,diamond),"neither inventory nor admin grant may fabricate crafting");
        veteran.getStats().setValue(veteran,Stats.ITEM_CRAFTED.get(CryptoEconomy.LAPTOP.get()),1);
        check.invoke(store,veteran);h.assertTrue(done(veteran,root),"saved actual crafting statistic recognized");
        veteran.getAdvancements().revoke(root,"crafted");check.invoke(store,veteran);
        h.assertTrue(!done(veteran,root),"history migration does not run twice");
        var other=server.getRecipeManager().byKey(id("laptop_keyboard")).orElseThrow();
        fresh.triggerRecipeCrafted(other,List.of());h.assertTrue(!done(fresh,root),"different recipe cannot grant");
        fresh.triggerRecipeCrafted(server.getRecipeManager().byKey(id("laptop")).orElseThrow(),List.of());
        h.assertTrue(done(fresh,root)&&done(fresh,diamond),"actual laptop recipe immediately reveals server-earned tiers");
        var netherite=mgr.getAdvancement(id("achievement/mining/netherite"));
        h.assertTrue(!done(fresh,netherite),"locked next tier not granted");
        fresh.getAdvancements().award(netherite,"earned");refresh.invoke(null,fresh,minedMask);
        h.assertTrue(!done(fresh,netherite)&&done(fresh,diamond),"stale native tier revoked without harming earned tiers");
        var z=BigInteger.ZERO;
        var s=new AchievementRules.Stats(new BigInteger("100000000000"),0,z,0,0,0,0,new BigInteger("50000000000"),0,z,z,false,z,10,z,new BigInteger("25000"),new BigInteger("250000000000"));
        var reply=new AchievementWire.Reply(UUID.randomUUID(),new AchievementProgress.Snapshot(31<<20,s,true));
        var buf=new FriendlyByteBuf(Unpooled.buffer());try{
            reply.write(buf);
            h.assertTrue(reply.equals(AchievementWire.Reply.read(buf))&&!buf.isReadable(),"exact 250-billion cent wire roundtrip");
        }finally{buf.release();}
        h.succeed();
    }
}

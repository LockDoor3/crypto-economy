package com.sss.cryptoeconomy;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.sss.cryptoeconomy.achievement.AchievementRules;
import java.util.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;

import net.minecraft.server.players.PlayerList;
import net.minecraft.resources.*;
import net.minecraft.core.registries.Registries;

/** Actual registered command dispatcher on an isolated native server. */
@net.neoforged.neoforge.gametest.GameTestHolder("crypto_economy")
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class NativeAchievementCommandGameTest {
    @net.minecraft.gametest.framework.GameTest(template="empty",batch="achievement_core",timeoutTicks=300)
    public static void verifyCommands(net.minecraft.gametest.framework.GameTestHelper h)throws Exception{
        nativeRun(h.getLevel().getServer());h.succeed();
    }

    private static int checks;
    private static final String PREFIX="crypto_economy achievement ";
    private static void must(boolean condition,String name){checks++;if(!condition)throw new AssertionError(name);}
    private static ServerPlayer player(MinecraftServer server,String name){
        return new ServerPlayer(server,server.overworld(),new GameProfile(UUID.randomUUID(),name),ClientInformation.createDefault()){
            @Override public void sendSystemMessage(net.minecraft.network.chat.Component message,boolean overlay){}
        };
    }
    private static CommandSourceStack level(CommandSourceStack src,int level){
        return src.withPermission(level).withSuppressedOutput();
    }
    private static int prefix(int tier){
        int result=0;
        for(var c:AchievementRules.Category.values())result|=((1<<(tier+1))-1)<<(c.ordinal()*5);
        return result;
    }
    @SuppressWarnings("unchecked") public static void nativeRun(MinecraftServer server)throws Exception{
        checks=0;
        var actor=player(server,"CmdOwner");var other=player(server,"CmdOther");var third=player(server,"CmdThird");
        var dispatcher=server.getCommands().getDispatcher();
        var console=level(server.createCommandSourceStack(),4);
        var self=console.withEntity(actor);
        var weak=level(self,1);
        var nobody=level(self,0);
        var method=AchievementProgress.class.getDeclaredMethod("store",MinecraftServer.class);method.setAccessible(true);
        var store=method.invoke(null,server);var mask=store.getClass().getDeclaredMethod("mask",UUID.class);mask.setAccessible(true);
        var playersField=PlayerList.class.getDeclaredField("players");playersField.setAccessible(true);
        var players=(List<ServerPlayer>)playersField.get(server.getPlayerList());
        var mapField=PlayerList.class.getDeclaredField("playersByUUID");mapField.setAccessible(true);
        var map=(Map<UUID,ServerPlayer>)mapField.get(server.getPlayerList());
        for(var p:List.of(actor,other,third)){players.add(p);map.put(p.getUUID(),p);}
        try{
            for(var command:List.of("shop copper","shop gold CmdOther","all","all iron","all CmdThird","all gold CmdOther")){
                for(var denied:List.of(weak,nobody)){
                    try{dispatcher.execute(PREFIX+command,denied);throw new AssertionError("Unauthorized execute: "+command);}
                    catch(CommandSyntaxException expected){checks++;}
                    var parsed=dispatcher.parse(PREFIX+command,self);
                    var ctx=parsed.getContext().build(PREFIX+command).copyFor(denied);
                    must(ctx.getCommand().run(ctx)==0,"stale callback denies: "+command);
                }
            }
            must((int)mask.invoke(store,actor.getUUID())==0&&(int)mask.invoke(store,other.getUUID())==0,"No unauthorized mask change");
            must(dispatcher.execute(PREFIX+"shop copper",self)==1,"old self category syntax works");
            int shop=AchievementRules.Category.SHOP.ordinal()*5;
            must((int)mask.invoke(store,actor.getUUID())==(1<<shop),"self copper only");
            must(dispatcher.execute(PREFIX+"shop netherite CmdOther",self)==1,"target syntax");
            must((int)mask.invoke(store,other.getUUID())==(31<<shop),"all preceding tiers, target only");
            must(dispatcher.execute(PREFIX+"all iron CmdOther",self)==1,"all targeted chosen tier");
            int expected=prefix(1)|(31<<shop);
            must((int)mask.invoke(store,other.getUUID())==expected,"all grants preserve higher tier");
            must(dispatcher.execute(PREFIX+"all copper CmdOther",self)==0&&(int)mask.invoke(store,other.getUUID())==expected,"lower all is idempotent");
            must(dispatcher.execute(PREFIX+"all gold",self)==1&&(int)mask.invoke(store,actor.getUUID())==prefix(2),"all chosen self tier");
            must(dispatcher.execute(PREFIX+"all",self)==1&&(int)mask.invoke(store,actor.getUUID())==((1<<30)-1),"all bare self Netherite");
            must(dispatcher.execute(PREFIX+"all",self)==0,"all already complete");
            must(dispatcher.execute(PREFIX+"all CmdThird",console)==1&&(int)mask.invoke(store,third.getUUID())==((1<<30)-1),"console direct target is allowed");
            must(dispatcher.execute(PREFIX+"all",console)==0&&dispatcher.execute(PREFIX+"all iron",console)==0&&dispatcher.execute(PREFIX+"shop gold",console)==0,"console must specify a player");
            must(dispatcher.execute(PREFIX+"all netherite CmdOther",console)==1&&(int)mask.invoke(store,other.getUUID())==((1<<30)-1),"console chosen target and tier");
            var manager=server.getAdvancements();var root=manager.get(ResourceLocation.fromNamespaceAndPath("crypto_economy","achievement/root"));
            must(!actor.getAdvancements().getOrStartProgress(root).isDone(),"admin achievement grant never fabricates laptop craft root");
            var recipe=server.getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath("crypto_economy","laptop")).orElseThrow();
            actor.triggerRecipeCrafted(recipe,List.of());
            must(actor.getAdvancements().getOrStartProgress(root).isDone(),"real root can still open");
            for(var category:AchievementRules.Category.values())for(var tier:AchievementRules.Tier.values()){
                var id=ResourceLocation.fromNamespaceAndPath("crypto_economy","achievement/"+category.name().toLowerCase(Locale.ROOT)+"/"+tier.name().toLowerCase(Locale.ROOT));
                must(actor.getAdvancements().getOrStartProgress(manager.get(id)).isDone(),"native root sync "+id);
                must(!other.getAdvancements().getOrStartProgress(manager.get(id)).isDone(),"other still root-locked "+id);
            }
            var save=store.getClass().getDeclaredMethod("save",net.minecraft.nbt.CompoundTag.class,net.minecraft.core.HolderLookup.Provider.class);save.setAccessible(true);
            var ctor=store.getClass().getDeclaredConstructor(net.minecraft.nbt.CompoundTag.class);ctor.setAccessible(true);
            var reloaded=ctor.newInstance(save.invoke(store,new net.minecraft.nbt.CompoundTag(),null));
            must((int)mask.invoke(reloaded,actor.getUUID())==((1<<30)-1),"bulk grant persistence");
            System.out.println("NativeAchievementCommandTest PASS: "+checks+" checks");
        }finally{
            for(var p:List.of(actor,other,third)){players.remove(p);map.remove(p.getUUID());p.getAdvancements().stopListening();}
        }
    }
}

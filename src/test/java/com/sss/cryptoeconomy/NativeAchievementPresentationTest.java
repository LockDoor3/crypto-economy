package com.sss.cryptoeconomy;

import com.mojang.authlib.GameProfile;
import com.sss.cryptoeconomy.achievement.AchievementRules.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import net.minecraft.advancements.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAdvancementsPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.stats.Stats;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import io.netty.channel.ChannelFutureListener;

public final class NativeAchievementPresentationTest {
    private static int checks;
    private static void must(boolean yes,String message){checks++;if(!yes)throw new AssertionError(message);}
    private static Identifier id(String path){return Identifier.fromNamespaceAndPath("crypto_economy",path);}
    private static Identifier aId(Category c,Tier t){return id("achievement/"+c.name().toLowerCase(Locale.ROOT)+"/"+t.name().toLowerCase(Locale.ROOT));}
    private static boolean done(ServerPlayer p,AdvancementHolder a){return p.getAdvancements().getOrStartProgress(a).isDone();}
    private static final class Capture extends ServerGamePacketListenerImpl {
        final List<Packet<?>> packets=new ArrayList<>();
        Capture(MinecraftServer server,ServerPlayer player){
            super(server,new Connection(PacketFlow.SERVERBOUND),player,CommonListenerCookie.createInitial(player.getGameProfile(),false));
        }
        @Override public void send(Packet<?> p){packets.add(p);}
        @Override public void send(Packet<?> p,ChannelFutureListener listener){packets.add(p);}
        long chats(){
            return packets.stream().filter(p->p instanceof ClientboundSystemChatPacket c&&!c.overlay()&&
                c.content().getContents() instanceof TranslatableContents t&&t.getKey().startsWith("chat.type.advancement.")).count();
        }
        boolean toast(Identifier id){
            return packets.stream().filter(p->p instanceof ClientboundUpdateAdvancementsPacket).map(p->(ClientboundUpdateAdvancementsPacket)p)
                .anyMatch(p->!p.shouldReset()&&p.showAdvancements()&&p.progress().containsKey(id)&&p.progress().get(id).isDone());
        }
        void clear(){packets.clear();}
    }
    private static void waitFor(MinecraftServer server,BooleanSupplier condition,String message){
        long timeout=System.nanoTime()+10_000_000_000L;
        server.managedBlock(()->condition.getAsBoolean()||System.nanoTime()>timeout);
        must(condition.getAsBoolean(),message);
    }
    private static void craft(ServerPlayer sp,AdvancementHolder root){
        var grid=new CraftingMenu(222,sp.getInventory(),ContainerLevelAccess.create(sp.level(),sp.blockPosition()));
        String[] slots={"crypto_economy:laptop_monitor","crypto_economy:laptop_keyboard","","minecraft:iron_ingot","minecraft:diamond","minecraft:iron_ingot","minecraft:copper_ingot","crypto_economy:laptop_motherboard","minecraft:copper_ingot"};
        for(int i=0;i<slots.length;i++)if(!slots[i].isEmpty())grid.getSlot(1+i).set(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(slots[i]))));
        var result=grid.getResultSlot();var laptop=CryptoEconomy.LAPTOP.get();
        must(result.getItem().is(laptop)&&!done(sp,root),"craft preview never grants root");
        var out=result.remove(1);result.onTake(sp,out);
        must(out.is(laptop)&&sp.getStats().getValue(Stats.ITEM_CRAFTED,laptop)==1&&done(sp,root),"physical crafting result & stat");
        for(int k=1;k<=9;k++)must(grid.getSlot(k).getItem().isEmpty(),"craft consumes input");
    }
    @SuppressWarnings("unchecked") public static void nativeRun(MinecraftServer server)throws Exception{
        if(!Boolean.getBoolean("crypto.economy.nativePresentationFixture"))throw new IllegalStateException("Isolated test only");
        checks=0;
        var manager=server.getAdvancements();
        var root=manager.get(id("achievement/root"));
        must(root.value().display().orElseThrow().showToast()&&root.value().display().get().announceToChat(),"root toast/chat");
        for(var c:Category.values())for(var t:Tier.values()){
            var display=manager.get(aId(c,t)).value().display().orElseThrow();
            must(display.showToast()&&display.announceToChat()&&!display.hidden()&&!display.icon().create().isEmpty(),"display: "+c+"/"+t);
            var expected=t==Tier.NETHERITE?AdvancementType.CHALLENGE:t.ordinal()>=2?AdvancementType.GOAL:AdvancementType.TASK;
            must(display.type()==expected,"frame "+c+"/"+t);
        }
        var p=new ServerPlayer(server,server.overworld(),new GameProfile(UUID.randomUUID(),"SyncFixture"),ClientInformation.createDefault());
        var capture=new Capture(server,p);
        var playersField=PlayerList.class.getDeclaredField("players");playersField.setAccessible(true);
        var players=(List<ServerPlayer>)playersField.get(server.getPlayerList());
        var mapField=PlayerList.class.getDeclaredField("playersByUUID");mapField.setAccessible(true);
        var map=(Map<UUID,ServerPlayer>)mapField.get(server.getPlayerList());
        players.add(p);map.put(p.getUUID(),p);
        var rules=p.level().getGameRules();boolean previous=rules.get(GameRules.SHOW_ADVANCEMENT_MESSAGES);
        try{
            var ech=manager.get(aId(Category.EXCHANGE,Tier.COPPER));
            var general=Category.GENERAL;
            var copper=manager.get(aId(general,Tier.COPPER));var iron=manager.get(aId(general,Tier.IRON));var gold=manager.get(aId(general,Tier.GOLD));
            var diamond=manager.get(aId(general,Tier.DIAMOND));var netherite=manager.get(aId(general,Tier.NETHERITE));
            rules.set(GameRules.SHOW_ADVANCEMENT_MESSAGES,false,server);
            p.getAdvancements().award(ech,"earned");must(done(p,ech),"fixture orphan");
            p.getAdvancements().flushDirty(p,true);capture.clear();
            rules.set(GameRules.SHOW_ADVANCEMENT_MESSAGES,true,server);
            var console=server.createCommandSourceStack().withSuppressedOutput();
            var dispatcher=server.getCommands().getDispatcher();
            must(dispatcher.execute("crypto_economy crypto give SyncFixture USDT 50000",console)==1,"actual give before root");
            var m=AchievementProgress.class.getDeclaredMethod("store",MinecraftServer.class);m.setAccessible(true);
            var store=m.invoke(null,server);var mask=store.getClass().getDeclaredMethod("mask",UUID.class);mask.setAccessible(true);
            waitFor(server,()->{
                try{return (((int)mask.invoke(store,p.getUUID()))&3)==3&&!done(p,ech);}catch(Exception e){throw new RuntimeException(e);}
            },"committed wallet event grants server copper+iron and removes orphan");
            must(!done(p,root)&&!done(p,copper)&&!done(p,iron),"root gate preserves first craft");
            p.getAdvancements().flushDirty(p,true);
            must(capture.chats()==0&&!capture.toast(copper.id()),"no fake announce or toast before craft");
            capture.clear();
            craft(p,root);
            must(done(p,copper)&&done(p,iron),"earned tiers sync synchronously at craft");
            p.getAdvancements().flushDirty(p,true);
            must(capture.chats()==3&&capture.toast(root.id())&&capture.toast(copper.id())&&capture.toast(iron.id()),"root plus stored two tiers emit standard chat and toast packets exactly once");
            capture.clear();
            var ctor=LaptopMenu.class.getDeclaredConstructors()[0];ctor.setAccessible(true);
            p.containerMenu=(LaptopMenu)ctor.newInstance(444,null,UUID.randomUUID(),false,false,p,p.getInventory(),List.of(),0,java.math.BigInteger.ZERO);
            must(dispatcher.execute("crypto_economy crypto give SyncFixture USDT 950000",console)==1,"actual give with laptop open");
            waitFor(server,()->done(p,gold),"open-laptop native Gold");
            p.getAdvancements().flushDirty(p,true);
            must(capture.chats()==1&&capture.toast(gold.id()),"gold chat+toast");
            capture.clear();
            p.containerMenu=p.inventoryMenu;
            must(dispatcher.execute("crypto_economy crypto give SyncFixture USDT 49000000",console)==1,"actual give without open UI");
            waitFor(server,()->done(p,diamond),"closed-laptop native Diamond");
            p.getAdvancements().flushDirty(p,true);
            must(capture.chats()==1&&capture.toast(diamond.id()),"diamond chat+toast");
            capture.clear();
            rules.set(GameRules.SHOW_ADVANCEMENT_MESSAGES,false,server);
            must(dispatcher.execute("crypto_economy crypto give SyncFixture USDT 950000000",console)==1,"actual give netherite");
            waitFor(server,()->done(p,netherite),"netherite reached");
            p.getAdvancements().flushDirty(p,true);
            must(capture.chats()==0&&capture.toast(netherite.id()),"gamerule suppresses chat not toast");
            rules.set(GameRules.SHOW_ADVANCEMENT_MESSAGES,true,server);
            capture.clear();
            for(var c:Category.values())if(c!=general){
                must(dispatcher.execute("crypto_economy achievement "+c.name().toLowerCase(Locale.ROOT)+" copper SyncFixture",console)==1,"grant "+c);
                var a=manager.get(aId(c,Tier.COPPER));must(done(p,a),"native "+c);
            }
            p.getAdvancements().flushDirty(p,true);
            must(capture.chats()==5,"each other branch announces once");
            for(var c:Category.values())if(c!=general)must(capture.toast(aId(c,Tier.COPPER)),"native toast "+c);
            capture.clear();
            var sync=AchievementProgress.class.getDeclaredMethod("nativeAchievements",ServerPlayer.class,int.class);sync.setAccessible(true);
            sync.invoke(null,p,(int)mask.invoke(store,p.getUUID()));
            sync.invoke(null,p,(int)mask.invoke(store,p.getUUID()));
            p.getAdvancements().flushDirty(p,true);
            must(capture.chats()==0&&capture.packets.stream().noneMatch(q->q instanceof ClientboundUpdateAdvancementsPacket),"no repeat messages on sync");
            p.getAdvancements().save();
            var second=new ServerPlayer(server,server.overworld(),p.getGameProfile(),ClientInformation.createDefault());
            var secondCapture=new Capture(server,second);second.getAdvancements().reload(manager);secondCapture.clear();
            sync.invoke(null,second,(int)mask.invoke(store,p.getUUID()));second.getAdvancements().flushDirty(second,true);
            must(secondCapture.chats()==0&&secondCapture.packets.stream().filter(q->q instanceof ClientboundUpdateAdvancementsPacket).map(q->(ClientboundUpdateAdvancementsPacket)q).noneMatch(q->!q.shouldReset()&&q.showAdvancements()),"rejoin cannot repeat chat / toasts");
            System.out.println("NativeAchievementPresentationTest PASS: "+checks+" checks");
        }finally{
            rules.set(GameRules.SHOW_ADVANCEMENT_MESSAGES,previous,server);
            p.containerMenu=p.inventoryMenu;players.remove(p);map.remove(p.getUUID());p.getAdvancements().clearTriggers();
        }
    }
}

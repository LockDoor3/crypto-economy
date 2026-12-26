package com.sss.gambling;

import com.mojang.authlib.GameProfile;
import com.sss.cryptoeconomy.WorldDataPaths;
import com.sss.cryptoexchange.economy.GameWallet;
import io.netty.channel.ChannelFutureListener;
import java.math.BigInteger;
import java.nio.file.*;
import java.util.*;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.server.network.*;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import static com.sss.gambling.GamblingNetwork.*;

/** Opt-in test only. Real ServerPlayer, native persistent NBT, actual economy worker,
 * normal close hook and a stale-player-NBT replacement in a disposable server. */
@EventBusSubscriber(modid="crypto_economy")
public final class NativeGamblingJournalFixture {
    private static boolean done;
    private static int checks;
    private static void must(boolean yes,String what){checks++;if(!yes)throw new AssertionError(what);}
    private static final class Capture extends ServerGamePacketListenerImpl {
        Capture(MinecraftServer server,ServerPlayer p){
            super(server,new Connection(PacketFlow.SERVERBOUND),p,CommonListenerCookie.createInitial(p.getGameProfile(),false));
        }
        @Override public void send(Packet<?> p){}
        @Override public void send(Packet<?> p,ChannelFutureListener listener){}
    }
    private static ServerPlayer make(MinecraftServer server,GameProfile profile){
        var p=new ServerPlayer(server,server.overworld(),profile,ClientInformation.createDefault());new Capture(server,p);return p;
    }
    @SuppressWarnings("unchecked")
    private static void verify(MinecraftServer server)throws Exception{
        var playersF=PlayerList.class.getDeclaredField("players");playersF.setAccessible(true);
        var mapF=PlayerList.class.getDeclaredField("playersByUUID");mapF.setAccessible(true);
        var list=(List<ServerPlayer>)playersF.get(server.getPlayerList());
        var map=(Map<UUID,ServerPlayer>)mapF.get(server.getPlayerList());
        var profile=new GameProfile(UUID.randomUUID(),"GamblingFixture");
        var p=make(server,profile);list.add(p);map.put(p.getUUID(),p);
        var sessionF=GamblingServer.class.getDeclaredField("SESSIONS");sessionF.setAccessible(true);
        var sessions=(Map<UUID,?>)sessionF.get(null);
        var provider=GamblingServer.class.getDeclaredMethod("provider",ServerPlayer.class);provider.setAccessible(true);
        var wallet=provider.invoke(null,p);
        long wage=10000;
        Path root=WorldDataPaths.directory(server.getWorldPath(LevelResource.ROOT));
        var journal=new GamblingRoundJournal(root,p.getUUID());
        try{
            must(GameWallet.change(server,p.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(wage*4)),"native fixture funds");
            GamblingServer.login(new PlayerEvent.PlayerLoggedInEvent(p));
            var session=sessions.get(p.getUUID());
            must(session!=null && journal.read(true)!=null,"login creates native journal");
            var play=GamblingServer.class.getDeclaredMethod("play",ServerPlayer.class,wallet.getClass(),session.getClass(),Request.class,long.class);
            play.setAccessible(true);
            String accepted=(String)play.invoke(null,p,wallet,session,new Request(MINES,-1,UUID.randomUUID(),wage,0,1),net.minecraft.util.Util.getMillis());
            must(accepted.equals("running"),"paid native Mines start: "+accepted);
            must(GameWallet.balance(server,p.getUUID()).longValueExact()==wage*3,"one actual stake");
            must(journal.read(true).before().contains("pending"),"stake state present before vanilla player save");
            GamblingServer.beforeEconomyStop(server);
            must(!journal.read(true).before().contains("pending"),"clean stop hook commits a terminal loss");
            must(journal.read(true).before().getLongOr("played",0L)==1,"one settled row");
            must(GameWallet.balance(server,p.getUUID()).longValueExact()==wage*3,"clean stop not refund");
            GamblingServer.logout(new PlayerEvent.PlayerLoggedOutEvent(p));
            list.remove(p);map.remove(p.getUUID());p.getAdvancements().clearTriggers();
            p=make(server,profile);list.add(p);map.put(p.getUUID(),p);
            must(!p.getPersistentData().getCompoundOrEmpty(Player.PERSISTED_NBT_TAG).contains("crypto_economy_gambling_usdt_cent_v1"),"fresh player mirror");
            GamblingServer.login(new PlayerEvent.PlayerLoggedInEvent(p));
            must(GamblingServer.achievementStats(p).turnover().longValueExact()==wage,"history restores to stale native player");
            must(GameWallet.balance(server,p.getUUID()).longValueExact()==wage*3,"relogin did not refund or replay");
            session=sessions.get(p.getUUID());wallet=provider.invoke(null,p);
            accepted=(String)play.invoke(null,p,wallet,session,new Request(MINES,-1,UUID.randomUUID(),wage,0,1),net.minecraft.util.Util.getMillis());
            must(accepted.equals("running"),"second native stake");
            GamblingServer.logout(new PlayerEvent.PlayerLoggedOutEvent(p));
            must(GameWallet.balance(server,p.getUUID()).longValueExact()==wage*2,"ordinary disconnect not refund");
            must(journal.read(true).before().getLongOr("played",0L)==2 && !journal.read(true).before().contains("pending"),"ordinary disconnect one terminal row");
            must(Files.isRegularFile(root.resolve("gambling-rounds").resolve(profile.id()+".bin")),"sidecar scoped to actual world/owner");
        }finally{
            list.remove(p); map.remove(p.getUUID());p.getAdvancements().clearTriggers();
        }
    }
    @SubscribeEvent public static void onTick(ServerTickEvent.Post event)throws Exception{
        if(done||!Boolean.getBoolean("crypto.economy.gamblingJournalNativeFixture")||event.getServer().getTickCount()<5)return;
        Path cwd=Path.of(".").toAbsolutePath().normalize();
        if(!cwd.getFileName().toString().equals("server")||!cwd.getParent().getFileName().toString().equals("journal-native-fixture"))
            throw new IllegalStateException("Disposable fixture directory only");
        done=true;
        try{
            verify(event.getServer());
            Files.writeString(cwd.resolve("journal-native-results.txt"),"PASS: "+checks+" actual ServerPlayer, wallet, clean-stop, disconnect and player-mirror checks\n");
        }catch(Throwable failure){
            Files.writeString(cwd.resolve("journal-native-results.txt"),"FAIL: "+failure+"\n");
            throw failure;
        }finally{event.getServer().halt(false);}
    }
}

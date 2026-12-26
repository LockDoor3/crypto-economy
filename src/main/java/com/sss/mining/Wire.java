package com.sss.mining;

import com.sss.cryptoeconomy.CryptoEconomy;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import java.util.*;

@Mod.EventBusSubscriber(modid=CryptoEconomy.ID)
public final class Wire {
    record Request(int menu,int action,String name){}
    record Update(int menu,CompoundTag data){}
    record MiningRules(boolean enabled,int micros){
        static MiningRules current(){
            return new MiningRules(com.sss.cryptoeconomy.MiningPayoutSettings.enabled(),
                com.sss.cryptoeconomy.MiningPayoutSettings.multiplier().movePointRight(6).intValueExact());
        }
    }
    private static final Map<net.minecraft.server.MinecraftServer,MiningRules> sentRules=new WeakHashMap<>();
    static final SimpleChannel NET=NetworkRegistry.newSimpleChannel(Mining.id("control"),()->"5","5"::equals,"5"::equals);
    static void init(){
        NET.messageBuilder(Request.class,0,NetworkDirection.PLAY_TO_SERVER)
            .encoder((r,b)->{b.writeInt(r.menu);b.writeInt(r.action);b.writeUtf(r.name,16);})
            .decoder(b->new Request(b.readInt(),b.readInt(),b.readUtf(16)))
            .consumerMainThread((r,c)->handle(c.get().getSender(),r)).add();
        NET.messageBuilder(Update.class,1,NetworkDirection.PLAY_TO_CLIENT)
            .encoder((r,b)->{b.writeInt(r.menu);b.writeNbt(r.data);})
            .decoder(b->new Update(b.readInt(),b.readNbt()))
            .consumerMainThread((r,c)->Client.receive(r)).add();
        NET.messageBuilder(MiningRules.class,2,NetworkDirection.PLAY_TO_CLIENT)
            .encoder((r,b)->{b.writeBoolean(r.enabled());b.writeVarInt(r.micros());})
            .decoder(b->new MiningRules(b.readBoolean(),b.readVarInt()))
            .consumerMainThread((r,c)->Client.receiveRules(r,c.get().getNetworkManager())).add();
    }
    static void send(ServerPlayer p,int menu,CompoundTag data){
        NET.send(PacketDistributor.PLAYER.with(()->p),new Update(menu,data));
    }
    public static void sendPayout(ServerPlayer p,int menu,CompoundTag data){
        send(p,menu,data);
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent event){
        if(event.phase==TickEvent.Phase.END&&event.player instanceof ServerPlayer p&&p.tickCount%200==10)
            send(p,-2,Exchange.prices(p.server));
    }
    @SubscribeEvent public static void login(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e){
        if(e.getEntity() instanceof ServerPlayer p){
            Claims.get(p.server).remember(p.getGameProfile());
            NET.send(PacketDistributor.PLAYER.with(()->p),MiningRules.current());
        }
    }
    @SubscribeEvent public static void payouts(TickEvent.ServerTickEvent event){
        if(event.phase==TickEvent.Phase.END&&event.getServer().getTickCount()%20==0){
            var server=event.getServer();
            var rules=MiningRules.current();
            var previous=sentRules.put(server,rules);
            if(!rules.equals(previous))for(var player:server.getPlayerList().getPlayers())
                NET.send(PacketDistributor.PLAYER.with(()->player),rules);
            Claims.get(server).flush(server);
        }
    }
    static void sync(Panel m,ServerPlayer p){
        Rig r=m.rig;
        var t=new CompoundTag();
        t.putInt("Energy",r.io.energy);t.putInt("Status",r.status);t.putInt("Ticks",r.progress);
        t.putInt("SpeedInstalled",r.slot(UpgradeCard.FIRST).getCount());t.putInt("SpeedLimit",r.upgradeLimit(UpgradeCard.FIRST));t.putInt("Capacity",r.capacity());
        t.putBoolean("On",r.enabled);t.putInt("Mode",r.mode);t.putInt("Coin",r.coin);
        t.putString("Name",r.name);t.putInt("Online",r.recipient==null?0:p.server.getPlayerList().getPlayer(r.recipient)==null?1:2);
        t.putInt("Power",r.power);t.putInt("Count",r.count);t.putLong("Hash",r.hash);
        t.putBoolean("Public",r.publicAccess);t.putBoolean("OwnerAccess",r.owns(p));
        t.putBoolean("Upgrades",m.upgrades);t.putInt("Install",m.progress);
        t.putBoolean("Queued",Claims.get(p.server).pending(r.recipient,Rules.COINS[r.coin]));
        send(p,m.containerId,t);
    }
    static final Map<ServerPlayer,Integer> cooldown=new WeakHashMap<>();
    static void handle(ServerPlayer p,Request req){
        if(p==null)return;
        if(req.action==20||req.action==12){
            if(p.tickCount<cooldown.getOrDefault(p,0))return;
            cooldown.put(p,p.tickCount+10);
        }
        if(req.action==20){send(p,-1,Claims.get(p.server).view(p.getUUID()));return;}
        if(!(p.containerMenu instanceof Panel m)||m.containerId!=req.menu||!m.stillValid(p))return;
        Rig r=m.rig;
        int a=req.action;
        if(a==21){
            if(!r.owns(p))return;
            r.publicAccess=!r.publicAccess;
            r.setChanged();sync(m,p);
            return;
        }
        if(a==0){
            if(!r.enabled&&(!com.sss.cryptoeconomy.MiningPayoutSettings.enabled()||r.recipient==null||r.count==0))return;
            r.enabled=!r.enabled;
        }else if(a==1)r.mode=(r.mode+1)%3;
        else if(a==2){
            m.upgrades=!m.upgrades;
            m.progress=r.installTicks;
            m.force=true;
        }else if(a>=30&&a<36)m.uninstall(6+(a-30)%3,a>=33);
        else if(m.upgrades)return;
        else if(a>=3&&a<=11&&!r.enabled){
            if(a-3!=r.coin){r.select(r.recipient,a-3);}
        }else if(a==12&&!r.enabled&&req.name.matches("[a-zA-Z0-9_]{1,16}")){
            var online=p.server.getPlayerList().getPlayerByName(req.name);
            UUID id=online!=null?online.getUUID():req.name.equalsIgnoreCase(r.ownerName)?r.owner:null;
            if(id==null){
                // Only known players, never manufacture an offline UUID for a typo.
                id=Claims.get(p.server).known(req.name);
            }
            if(!Objects.equals(id,r.recipient))r.select(id,r.coin);
            r.name=req.name;
        }else return;
        r.setChanged();sync(m,p);
    }
}


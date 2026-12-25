package com.sss.mining;

import com.sss.cryptoeconomy.CryptoEconomy;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.*;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.bus.api.SubscribeEvent;
import java.util.*;

@net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID)
public final class Wire {
    record Request(int menu,int action,String name) implements CustomPacketPayload {
        static final Type<Request> TYPE=new Type<>(Mining.id("mining_request"));
        @Override public Type<Request> type(){return TYPE;}
    }
    record Update(int menu,CompoundTag data) implements CustomPacketPayload {
        static final Type<Update> TYPE=new Type<>(Mining.id("mining_update"));
        @Override public Type<Update> type(){return TYPE;}
    }
    record MiningRules(boolean enabled,int micros) implements CustomPacketPayload {
        static final Type<MiningRules> TYPE=new Type<>(Mining.id("mining_rules"));
        @Override public Type<MiningRules> type(){return TYPE;}
        static MiningRules current(){
            return new MiningRules(com.sss.cryptoeconomy.MiningPayoutSettings.enabled(),
                com.sss.cryptoeconomy.MiningPayoutSettings.multiplier().movePointRight(6).intValueExact());
        }
    }
    private static final Map<net.minecraft.server.MinecraftServer,MiningRules> sentRules=new WeakHashMap<>();
    static void init(IEventBus bus){bus.addListener(Wire::register);}
    private static void register(RegisterPayloadHandlersEvent event){
        var registrar=event.registrar("mining-6");
        registrar.playToServer(Request.TYPE,StreamCodec.ofMember((r,b)->{b.writeInt(r.menu);b.writeInt(r.action);b.writeUtf(r.name,16);},
            b->new Request(b.readInt(),b.readInt(),b.readUtf(16))), (r,c)->{if(c.player() instanceof ServerPlayer p)handle(p,r);});
        registrar.playToClient(Update.TYPE,StreamCodec.ofMember((r,b)->{b.writeInt(r.menu);b.writeNbt(r.data);},
            b->new Update(b.readInt(),b.readNbt())),(r,c)->Client.receive(r));
        registrar.playToClient(MiningRules.TYPE,StreamCodec.ofMember((r,b)->{b.writeBoolean(r.enabled());b.writeVarInt(r.micros());},
            b->new MiningRules(b.readBoolean(),b.readVarInt())),(r,c)->Client.receiveRules(r,c.connection()));
    }
    static void request(Request req){net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(req);}
    static void send(ServerPlayer p,int menu,CompoundTag data){PacketDistributor.sendToPlayer(p,new Update(menu,data));}
    public static void sendPayout(ServerPlayer p,int menu,CompoundTag data){
        send(p,menu,data);
    }
    @SubscribeEvent public static void tick(PlayerTickEvent.Post event){
        if(event.getEntity() instanceof ServerPlayer p&&p.tickCount%200==10)
            send(p,-2,Exchange.prices(p.level().getServer()));
    }
    @SubscribeEvent public static void login(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent e){
        if(e.getEntity() instanceof ServerPlayer p){
            Claims.get(p.level().getServer()).remember(p.getGameProfile());
            PacketDistributor.sendToPlayer(p,MiningRules.current());
        }
    }
    @SubscribeEvent public static void payouts(ServerTickEvent.Post event){
        if(event.getServer().getTickCount()%20==0){
            var server=event.getServer();
            var rules=MiningRules.current();
            var previous=sentRules.put(server,rules);
            if(!rules.equals(previous))for(var player:server.getPlayerList().getPlayers())
                PacketDistributor.sendToPlayer(player,rules);
            Claims.get(server).flush(server);
        }
    }
    static void sync(Panel m,ServerPlayer p){
        Rig r=m.rig;
        var t=new CompoundTag();
        t.putInt("Energy",r.io.energy);t.putInt("Status",r.status);t.putInt("Ticks",r.progress);
        t.putInt("SpeedLimit",r.upgradeLimit(UpgradeCard.FIRST));t.putInt("Capacity",r.capacity());
        t.putBoolean("On",r.enabled);t.putInt("Mode",r.mode);t.putInt("Coin",r.coin);
        t.putString("Name",r.name);t.putInt("Online",r.recipient==null?0:p.level().getServer().getPlayerList().getPlayer(r.recipient)==null?1:2);
        t.putInt("Power",r.power);t.putInt("Count",r.count);t.putLong("Hash",r.hash);
        t.putBoolean("Public",r.publicAccess);t.putBoolean("OwnerAccess",r.owns(p));
        t.putBoolean("Upgrades",m.upgrades);t.putInt("Install",m.progress);
        t.putBoolean("Queued",Claims.get(p.level().getServer()).pending(r.recipient,Rules.COINS[r.coin]));
        send(p,m.containerId,t);
    }
    static final Map<ServerPlayer,Integer> cooldown=new WeakHashMap<>();
    static void handle(ServerPlayer p,Request req){
        if(p==null)return;
        if(req.action==20||req.action==12){
            if(p.tickCount<cooldown.getOrDefault(p,0))return;
            cooldown.put(p,p.tickCount+10);
        }
        if(req.action==20){send(p,-1,Claims.get(p.level().getServer()).view(p.getUUID()));return;}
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
            var online=p.level().getServer().getPlayerList().getPlayerByName(req.name);
            UUID id=online!=null?online.getUUID():req.name.equalsIgnoreCase(r.ownerName)?r.owner:null;
            if(id==null){
                // Only known players, never manufacture an offline UUID for a typo.
                id=Claims.get(p.level().getServer()).known(req.name);
            }
            if(!Objects.equals(id,r.recipient))r.select(id,r.coin);
            r.name=req.name;
        }else return;
        r.setChanged();sync(m,p);
    }
}


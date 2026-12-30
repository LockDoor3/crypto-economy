package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.teams.TeamData;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.TeamWallet;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.TimeUnit;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** Fetch only the currently hovered balance. The client never grants permission. */
final class TeamBalanceWire {
    private TeamBalanceWire(){}
    static final long RATE=TimeUnit.MILLISECONDS.toNanos(750);
    static final long MAX_CACHE=TimeUnit.MILLISECONDS.toNanos(1500);
    static final long FLIGHT_TIMEOUT=TimeUnit.SECONDS.toNanos(2);
    private static final UUID NONE=new UUID(0,0);
    private static final int MAX_AMOUNT_DIGITS=128;
    private static final Map<ServerPlayer,Gate> REQUESTS=new WeakHashMap<>();
    static record Scope(UUID owner,int menu,UUID session,UUID target){}
    record Request(int menu,UUID session,UUID target,UUID requestId) implements CustomPacketPayload{
        static final Type<Request> TYPE=id("balance_hover");
        static final StreamCodec<FriendlyByteBuf,Request> CODEC=StreamCodec.ofMember((v,b)->{
            b.writeVarInt(v.menu);b.writeUUID(v.session);b.writeUUID(v.target);b.writeUUID(v.requestId);
        },b->new Request(b.readVarInt(),b.readUUID(),b.readUUID(),b.readUUID()));
        @Override public Type<Request> type(){return TYPE;}
    }
    record Reply(Scope scope,UUID requestId,BigInteger cents) implements CustomPacketPayload{
        static final Type<Reply> TYPE=id("balance_hover_reply");
        static final StreamCodec<FriendlyByteBuf,Reply> CODEC=StreamCodec.ofMember((v,b)->{
            b.writeUUID(v.scope.owner());b.writeVarInt(v.scope.menu());b.writeUUID(v.scope.session());b.writeUUID(v.scope.target());b.writeUUID(v.requestId);
            b.writeBoolean(v.cents!=null);
            if(v.cents!=null){
                String value=v.cents.toString();
                if(v.cents.signum()<0||value.length()>MAX_AMOUNT_DIGITS)throw new IllegalArgumentException("Invalid hover balance");
                b.writeUtf(value,MAX_AMOUNT_DIGITS);
            }
        },b->{
            var scope=new Scope(b.readUUID(),b.readVarInt(),b.readUUID(),b.readUUID());
            UUID token=b.readUUID();
            if(!b.readBoolean())return new Reply(scope,token,null);
            String value=b.readUtf(MAX_AMOUNT_DIGITS);
            if(value.isEmpty()||!value.chars().allMatch(c->c>='0'&&c<='9')||(value.length()>1&&value.charAt(0)=='0'))
                throw new IllegalArgumentException("Invalid hover balance");
            return new Reply(scope,token,new BigInteger(value));
        });
        @Override public Type<Reply> type(){return TYPE;}
    }
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> id(String key){
        return new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"teams/"+key));
    }

    /** One accepted request per viewer at a time; even denied authorized-menu requests are rate limited. */
    static final class Gate {
        private UUID active;
        private long last;
        private boolean seen;
        boolean begin(UUID request,long now){
            if(request==null||request.equals(NONE)||active!=null||(seen&&now-last<RATE))return false;
            active=request;last=now;seen=true;return true;
        }
        boolean finish(UUID request){
            if(!Objects.equals(active,request)||active==null)return false;
            active=null;return true;
        }
    }

    static boolean visibleTo(MinecraftServer server,UUID viewer,UUID target){
        if(server==null||viewer==null||target==null||viewer.equals(target)||!TeamData.multiplayer(server)
                ||!TeamData.effectiveAvailable(server))return false;
        var a=server.getPlayerList().getPlayer(viewer);
        var b=server.getPlayerList().getPlayer(target);
        return TeamData.eligiblePlayer(a)&&TeamData.eligiblePlayer(b)&&TeamData.mayViewBalance(server,viewer,target);
    }
    private static LaptopMenu menu(ServerPlayer viewer,Request request){
        var server=viewer.level().getServer();
        if(!TeamData.multiplayer(server)||!TeamData.effectiveAvailable(server)||!TeamData.eligiblePlayer(viewer)
                ||server.getPlayerList().getPlayer(viewer.getUUID())!=viewer
                ||!(viewer.containerMenu instanceof LaptopMenu m)||m.shop||m.containerId!=request.menu()
                ||!m.achievementSession().equals(request.session())||!m.stillValid(viewer))return null;
        return m;
    }
    static void register(PayloadRegistrar r){
        r.playToServer(Request.TYPE,Request.CODEC,(v,c)->{
            if(c.player() instanceof ServerPlayer player)request(player,v);
        });
        r.playToClient(Reply.TYPE,Reply.CODEC,(v,c)->Client.accept(v));
    }
    private static void request(ServerPlayer viewer,Request request){
        LaptopMenu m=menu(viewer,request);
        if(m==null||request.target().equals(NONE)||request.target().equals(viewer.getUUID()))return;
        var gate=REQUESTS.computeIfAbsent(viewer,ignored->new Gate());
        if(!gate.begin(request.requestId(),System.nanoTime()))return;
        var server=viewer.level().getServer();
        var target=server.getPlayerList().getPlayer(request.target());
        if(!visibleTo(server,viewer.getUUID(),request.target())){
            complete(viewer,m,request,gate,target,null,null);
            return;
        }
        final UUID funding;
        try{funding=TeamWallet.activeShopTeam(server,request.target());}
        catch(RuntimeException unavailable){complete(viewer,m,request,gate,target,null,null);return;}
        try{
            GameWallet.availableAsync(server,request.target(),funding).whenComplete((value,error)->
                    server.execute(()->complete(viewer,m,request,gate,target,funding,error==null?value:null)));
        }catch(RuntimeException unavailable){complete(viewer,m,request,gate,target,funding,null);}
    }
    private static void complete(ServerPlayer viewer,LaptopMenu original,Request request,Gate gate,
                                 ServerPlayer target,UUID funding,BigDecimal value){
        if(REQUESTS.get(viewer)!=gate||!gate.finish(request.requestId())||menu(viewer,request)!=original)return;
        var server=viewer.level().getServer();
        BigInteger cents=null;
        if(value!=null&&value.signum()>=0&&target!=null&&server.getPlayerList().getPlayer(request.target())==target
                &&visibleTo(server,viewer.getUUID(),request.target())){
            try{
                if(Objects.equals(funding,TeamWallet.activeShopTeam(server,request.target()))){
                    var exact=value.movePointRight(2).setScale(0,RoundingMode.DOWN).toBigIntegerExact();
                    if(exact.toString().length()<=MAX_AMOUNT_DIGITS)cents=exact;
                }
            }catch(RuntimeException unavailable){/* fail closed */}
        }
        PacketDistributor.sendToPlayer(viewer,new Reply(new Scope(viewer.getUUID(),request.menu(),request.session(),request.target()),request.requestId(),cents));
    }

    /** Only the hovered row is stored. Scope or visibility loss forgets data immediately. */
    static final class HoverCache {
        private Scope scope;
        private UUID pending;
        private BigInteger cents;
        private boolean sent,received;
        private long lastSend,lastReceive;
        void select(Scope next){
            if(Objects.equals(scope,next))return;
            scope=next;pending=null;cents=null;received=false;
        }
        UUID request(long now){
            if(scope==null||(pending!=null&&now-lastSend<FLIGHT_TIMEOUT)||(sent&&now-lastSend<RATE))return null;
            pending=UUID.randomUUID();lastSend=now;sent=true;return pending;
        }
        boolean accept(Reply reply,long now){
            if(scope==null||pending==null||!scope.equals(reply.scope())||!pending.equals(reply.requestId())
                    ||now-lastSend>=FLIGHT_TIMEOUT)return false;
            pending=null;cents=reply.cents();lastReceive=now;received=true;return true;
        }
        BigInteger value(long now){
            return scope!=null&&received&&now-lastReceive<MAX_CACHE?cents:null;
        }
    }
    static BigInteger hover(LaptopMenu menu,UUID target,boolean balanceVisible){
        return Client.hover(menu,target,balanceVisible);
    }
    static void clear(){Client.CACHE.select(null);}
    private static final class Client {
        static final HoverCache CACHE=new HoverCache();
        static BigInteger hover(LaptopMenu menu,UUID target,boolean balanceVisible){
            var player=net.minecraft.client.Minecraft.getInstance().player;
            if(!balanceVisible||target==null||menu==null||player==null||player.containerMenu!=menu
                    ||target.equals(player.getUUID())){
                CACHE.select(null);return null;
            }
            var scope=new Scope(player.getUUID(),menu.containerId,menu.achievementSession(),target);
            CACHE.select(scope);
            long now=System.nanoTime();UUID request=CACHE.request(now);
            if(request!=null)net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(
                    new Request(scope.menu(),scope.session(),scope.target(),request));
            return CACHE.value(now);
        }
        static void accept(Reply reply){
            var player=net.minecraft.client.Minecraft.getInstance().player;
            if(player==null||!player.getUUID().equals(reply.scope.owner())
                    ||!(player.containerMenu instanceof LaptopMenu m)||m.containerId!=reply.scope.menu()
                    ||!m.achievementSession().equals(reply.scope.session()))return;
            CACHE.accept(reply,System.nanoTime());
        }
    }
}

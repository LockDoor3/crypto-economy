package com.sss.cryptoeconomy.realty;

import static com.sss.cryptoeconomy.realty.RealtyOrdersCodec.*;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

/** The client may name one order and one intention, but never supplies an owner, an inventory, or money. */
public final class RealtyOrdersWire {
    private static final String VERSION="3";
    private static final SimpleChannel NET=NetworkRegistry.newSimpleChannel(new ResourceLocation("crypto_economy","realty_orders"),
            ()->VERSION,VERSION::equals,VERSION::equals);
    // Values must not retain their weak player keys; retained views expire even for a connected idle player.
    private static final Map<ServerPlayer,State> SESSIONS=Collections.synchronizedMap(new WeakHashMap<>());
    private static long now(){return System.nanoTime()/1_000_000L;}
    private static final int TTL=60_000;
    private static long nextSweep;
    static final class Ticket<T> {
        final UUID id,order; final T data; final long expires;
        Ticket(UUID order,T data,long now){this.id=UUID.randomUUID();this.order=order;this.data=data;expires=now+TTL;}
        boolean accepts(UUID order,UUID id,long now){return this.order.equals(order)&&this.id.equals(id)&&now<expires;}
    }
    private static final class Stream {
        final byte[] data; final UUID nonce;int sent;long expires;
        Stream(UUID nonce,byte[] data,long now){this.nonce=nonce;this.data=data;expires=now+15_000;}
    }
    private static final class State {
        Ticket<List<RealtyBuild.MissingMaterial>> missing;
        Ticket<RealtyBuild.SpeedChangeQuote> quote;
        Ticket<Mark> materials;
        Stream stream; long window;int requests;
        UUID lastNonce;
        boolean allowed(Request r,long now){
            if(now-window>=1_000){window=now;requests=0;}
            if(Objects.equals(lastNonce,r.nonce())||++requests>16)return false;
            lastNonce=r.nonce();return true;
        }
        void sweep(long n){
            if(missing!=null&&missing.expires<=n)missing=null;
            if(quote!=null&&quote.expires<=n)quote=null;
            if(materials!=null&&materials.expires<=n)materials=null;
            if(stream!=null&&stream.expires<=n)stream=null;
        }
    }
    public static void init(){
        NET.messageBuilder(Request.class,0,NetworkDirection.PLAY_TO_SERVER).encoder(Request::write).decoder(Request::read)
                .consumerMainThread((r,ctx)->onRequest(ctx.get().getSender(),r)).add();
        NET.messageBuilder(Slice.class,1,NetworkDirection.PLAY_TO_CLIENT).encoder(Slice::write).decoder(Slice::read)
                .consumerMainThread((s,ctx)->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->RealtyOrdersRemote.receive(s))).add();
        NET.messageBuilder(More.class,2,NetworkDirection.PLAY_TO_SERVER).encoder(More::write).decoder(More::read)
                .consumerMainThread((m,ctx)->onMore(ctx.get().getSender(),m)).add();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(RealtyOrdersWire::tick);
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(RealtyOrdersWire::logout);
    }
    private static void logout(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e){
        if(e.getEntity() instanceof ServerPlayer p)SESSIONS.remove(p);
    }
    private static void tick(net.minecraftforge.event.TickEvent.ServerTickEvent e){
        long n=now();if(e.phase!=net.minecraftforge.event.TickEvent.Phase.END||n<nextSweep)return;
        nextSweep=n+5_000;synchronized(SESSIONS){for(var s:SESSIONS.values())s.sweep(n);}
    }
    static void send(Request r){NET.sendToServer(r);}
    static void send(More m){NET.sendToServer(m);}
    private static void onRequest(ServerPlayer p,Request req){
        if(p==null)return;
        var s=SESSIONS.computeIfAbsent(p,k->new State());long n=now();
        if(!s.allowed(req,n))return;
        if(!RealtyMultiplayer.mayUseOrders(p)){reply(p,req.nonce(),new Reply());return;}
        s.stream=null;reply(p,req.nonce(),execute(p,req));
    }
    static Reply execute(ServerPlayer p,Request req){
        if(p==null)return new Reply();
        var s=SESSIONS.computeIfAbsent(p,k->new State());long n=now();s.sweep(n);
        try{
            var r=new Reply();var id=req.order();
            switch(req.op()){
                case LIST -> {r.orders=RealtyBuild.orders(p);r.hasMaterials=id!=null&&RealtyBuild.hasOrderMaterials(p,id);r.ok=true;}
                case DELETE -> r.ok=RealtyBuild.removeHistoryOrder(p,id);
                case PAUSE, RESUME -> {r.ok=RealtyBuild.setPaused(p,id,req.op()==Op.PAUSE);r.orders=RealtyBuild.orders(p);}
                case CANCEL -> {var outcome=RealtyBuild.cancel(p,id);r.ok=outcome.accepted();r.code=outcome.code();r.orders=RealtyBuild.orders(p);}
                case QUOTE -> {r.speed=RealtyBuild.pausedSpeed(p,id);r.ok=r.speed!=null;
                    r.quote=req.target()==null?null:RealtyBuild.speedChangeQuote(p,id,req.target());
                    if(req.target()==null&&r.ok)r.speedSnapshot=RealtyBuild.speedPickerSnapshot(p,id);
                    s.quote=r.quote==null?null:new Ticket<>(id,r.quote,n);r.ticket=s.quote==null?null:s.quote.id;}
                case RETUNE -> {var t=s.quote;if(t!=null&&t.accepts(id,req.ticket(),n)){
                    s.quote=null;var result=RealtyBuild.changeSpeed(p,id,t.data);r.ok=result.accepted();r.code=result.code();
                    }else r.code="quote_changed";r.orders=RealtyBuild.orders(p);}
                case MATERIALS -> {
                    var order=RealtyBuild.orders(p).stream().filter(o->o.id().equals(id)).findFirst().orElse(null);
                    r.mark=order==null?null:new Mark(order.status(),order.placed(),order.blocks());
                    r.changed=s.materials==null||!s.materials.accepts(id,req.ticket(),n)||!Objects.equals(s.materials.data,r.mark);
                    if(r.changed&&order!=null)r.materials=RealtyBuild.orderMaterials(p,id);
                    if(order!=null){if("waiting_materials".equals(order.status()))r.waiting=RealtyBuild.waitingOrderItem(p,id);
                        r.shortages=RealtyBuild.stockShortages(p,id);r.unstudied=RealtyBuild.unstudiedInOrder(p,id);}
                    if(r.changed)s.materials=order==null?null:new Ticket<>(id,r.mark,n);
                    r.ticket=s.materials==null?null:s.materials.id;r.ok=true;
                }
                case MISSING -> {
                    r.missing=RealtyBuild.missingMaterials(p,id);var old=s.missing;
                    if(old==null||!old.order.equals(id)||!old.data.equals(r.missing))s.missing=r.missing.isEmpty()?null:new Ticket<>(id,r.missing,n);
                    r.ticket=s.missing==null?null:s.missing.id;r.ok=true;
                }
                case DEPOSIT,SKIP -> {
                    var t=s.missing;if(t!=null && t.accepts(id,req.ticket(),n)){
                        s.missing=null; // one use; both operations re-check the entire fresh owner snapshot
                        r.ok=req.op()==Op.DEPOSIT?RealtyBuild.depositMissing(p,id,t.data):RealtyBuild.allowSkipMissing(p,id,t.data);
                    }
                }
            }
            return r;
        }catch(RuntimeException unavailable){
            com.mojang.logging.LogUtils.getLogger().warn("Could not process realty order {}",req.op(),unavailable);return new Reply();
        }
    }
    private static void reply(ServerPlayer p,UUID nonce,Reply result){
        byte[] bytes;
        try{bytes=encode(result);}catch(RuntimeException tooBig){bytes=encode(new Reply());}
        var payload=new Stream(nonce,bytes,now());
        if(bytes.length>CHUNK){
            long buffered=0;synchronized(SESSIONS){for(var active:SESSIONS.values())if(active.stream!=null)buffered+=active.stream.data.length;}
            if(buffered+bytes.length>2L*LIMIT)payload=new Stream(nonce,encode(new Reply()),now());
            else SESSIONS.computeIfAbsent(p,k->new State()).stream=payload;
        }
        emit(p,payload);
    }
    private static void onMore(ServerPlayer p,More m){
        if(p==null)return;var state=SESSIONS.get(p);if(state==null)return;var stream=state.stream;
        if(stream==null||stream.expires<=now()||!stream.nonce.equals(m.nonce())||stream.sent!=m.offset())return;
        if(!RealtyMultiplayer.mayUseOrders(p)){state.stream=null;return;}
        emit(p,stream);if(stream.sent==stream.data.length)state.stream=null;
    }
    private static void emit(ServerPlayer p,Stream stream){
        int offset=stream.sent;stream.sent=Math.min(stream.data.length,offset+CHUNK);stream.expires=now()+15_000;
        NET.send(PacketDistributor.PLAYER.with(()->p),new Slice(stream.nonce,stream.data.length,offset,Arrays.copyOfRange(stream.data,offset,stream.sent)));
    }
    private RealtyOrdersWire(){}
}

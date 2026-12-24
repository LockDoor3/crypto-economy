package com.sss.cryptoeconomy.realty;

import static com.sss.cryptoeconomy.realty.RealtyOrdersCodec.*;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/** All callbacks belong to one connection, one screen instance and one request. No mutation is retried. */
@EventBusSubscriber(modid="crypto_economy",value=Dist.CLIENT)
final class RealtyOrdersRemote {
    private static final Map<UUID,Pending> PENDING=new HashMap<>();
    private static final class Pending {
        final Screen screen;final ClientPacketListener connection;final Consumer<Reply> done;
        byte[] bytes;int cursor;long last=System.nanoTime();
        Pending(Screen screen,ClientPacketListener connection,Consumer<Reply> done){this.screen=screen;this.connection=connection;this.done=done;}
        boolean active(Minecraft mc){return screen==mc.gui.screen()&&connection!=null&&connection==mc.getConnection();}
    }
    static boolean ready(Minecraft mc){return mc!=null&&mc.player!=null&&mc.getConnection()!=null
            &&(RealtyRemoteClient.multiplayer()||mc.getSingleplayerServer()!=null);}
    static void call(Screen owner,Op op,UUID order,RealtySpeed speed,UUID ticket,Consumer<Reply> done){
        var mc=Minecraft.getInstance();if(!ready(mc)){done.accept(new Reply());return;}
        var connection=mc.getConnection();var player=mc.player;var request=new Request(UUID.randomUUID(),op,order,speed,ticket);
        if(!RealtyRemoteClient.multiplayer()){
            var server=mc.getSingleplayerServer();var id=player.getUUID();
            server.execute(()->{
                var result=RealtyOrdersWire.execute(server.getPlayerList().getPlayer(id),request);
                mc.execute(()->{if(mc.gui.screen()==owner&&mc.getConnection()==connection&&mc.player==player)done.accept(result);});
            });return;
        }
        PENDING.values().removeIf(p->!p.active(mc));
        if(PENDING.size()>=8){done.accept(new Reply());return;}
        var pending=new Pending(owner,connection,done);PENDING.put(request.nonce(),pending);
        try{net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(request);deadline(request.nonce(),pending);}
        catch(RuntimeException lost){finish(request.nonce(),pending,new Reply());}
    }
    private static void deadline(UUID id,Pending expected){
        java.util.concurrent.CompletableFuture.delayedExecutor(15,TimeUnit.SECONDS).execute(()->{
            var mc=Minecraft.getInstance();mc.execute(()->{
                if(PENDING.get(id)!=expected)return;
                if(!expected.active(mc)||System.nanoTime()-expected.last>=TimeUnit.SECONDS.toNanos(15))finish(id,expected,new Reply());
                else deadline(id,expected);
            });
        });
    }
    @SubscribeEvent static void clientPayloads(RegisterClientPayloadHandlersEvent event){event.register(Slice.TYPE,(m,c)->receive(m));}
    static void receive(Slice s){
        var p=PENDING.get(s.nonce());if(p==null)return;
        var mc=Minecraft.getInstance();
        if(!p.active(mc)){PENDING.remove(s.nonce());return;}
        try{
            if(!s.valid()||p.cursor!=s.offset()||p.bytes!=null&&p.bytes.length!=s.total())throw new IllegalArgumentException();
            p.last=System.nanoTime();
            if(s.offset()==0&&s.total()==s.bytes().length){finish(s.nonce(),p,decode(s.bytes()));return;}
            if(p.bytes==null)p.bytes=new byte[s.total()];
            System.arraycopy(s.bytes(),0,p.bytes,p.cursor,s.bytes().length);p.cursor+=s.bytes().length;
            if(p.cursor<p.bytes.length)net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new More(s.nonce(),p.cursor));
            else finish(s.nonce(),p,decode(p.bytes));
        }catch(RuntimeException invalid){finish(s.nonce(),p,new Reply());}
    }
    private static void finish(UUID id,Pending p,Reply r){
        if(PENDING.remove(id,p)&&p.active(Minecraft.getInstance()))p.done.accept(r);
    }
    private RealtyOrdersRemote(){}
}

package com.sss.cryptoeconomy.realty;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

@net.neoforged.fml.common.EventBusSubscriber(modid="crypto_economy",value=net.neoforged.api.distmarker.Dist.CLIENT)
final class RealtyRemoteClient{
    record Handle(UUID id,RealtyBuild.Offer view,BlockPos target){}
    record Begun(UUID token,RealtyLimits limits){}
    record Survey(UUID ticket,RealtyQuote.Quote quote,boolean afford,boolean blocked,RealtyBuild.Blocker blocker,int replacementCount,RealtySpeedSnapshot speedSnapshot){}
    static RealtyLimits limits=RealtyLimits.DEFAULT;
    static boolean multiplayer(){var c=Minecraft.getInstance();var s=c.getSingleplayerServer();return c.getConnection()!=null&&(s==null||s.isPublished());}
    private record Pending(net.minecraft.client.multiplayer.ClientPacketListener connection,long until,CompletableFuture<byte[]> result){}
    private static final Map<UUID,Pending> waiting=new HashMap<>();
    static <T> CompletableFuture<T> request(RealtyMultiplayer.Op op,Consumer<FriendlyByteBuf> out,Function<FriendlyByteBuf,T> in){
        var c=Minecraft.getInstance();if(!c.isSameThread())return c.submit(()->request(op,out,in)).thenCompose(v->v);
        if(c.getConnection()==null||waiting.size()>=48)return CompletableFuture.failedFuture(new IllegalStateException("Realty unavailable"));
        var id=UUID.randomUUID();var future=new CompletableFuture<byte[]>();
        try{var data=RealtyMultiplayer.bytes(out,RealtyMultiplayer.CLIENT_MAX);waiting.put(id,new Pending(c.getConnection(),System.nanoTime()+180_000_000_000L,future));
            net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new RealtyMultiplayer.Req(id,op,data));}
        catch(RuntimeException e){waiting.remove(id);future.completeExceptionally(e);}
        return future.thenApply(data->{var b=RealtyMultiplayer.read(data);try{return in.apply(b);}finally{b.release();}});
    }
    @net.neoforged.bus.api.SubscribeEvent static void clientPayloads(net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent event){event.register(RealtyMultiplayer.Reply.TYPE,(m,c)->receive(m));}
    static void receive(RealtyMultiplayer.Reply r){var p=waiting.remove(r.id());if(p==null)return;
        if(!r.ok()||p.connection()!=Minecraft.getInstance().getConnection())p.result().completeExceptionally(new IllegalStateException("Request unavailable"));
        else p.result().complete(r.body());}
    @net.neoforged.bus.api.SubscribeEvent public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post e){
        var c=Minecraft.getInstance().getConnection();long now=System.nanoTime();
        if(c==null)limits=RealtyLimits.DEFAULT;
        for(var id:List.copyOf(waiting.keySet())){var p=waiting.get(id);if(p!=null&&(p.connection()!=c||now-p.until()>0)){waiting.remove(id);p.result.completeExceptionally(new IllegalStateException("Session expired"));}}
    }
    static CompletableFuture<Handle> select(LitematicReader.Blueprint source,byte[] raw,BooleanSupplier live){
        var c=Minecraft.getInstance();var player=c.player;var world=c.level;if(player==null||world==null||!live.getAsBoolean())return CompletableFuture.failedFuture(new CancellationException());
        return request(RealtyMultiplayer.Op.BEGIN,b->{b.writeUtf(RealtyBuild.cleanName(source.name()),96);b.writeVarInt(raw.length);},
                b->new Begun(b.readUUID(),RealtyMultiplayer.limits(b)))
            .thenCompose(v->upload(raw,v,0,()->live.getAsBoolean()&&c.player==player&&c.level==world).thenCompose(done->
                request(RealtyMultiplayer.Op.SEAL,b->b.writeUUID(v.token()),b->{var center=b.readBlockPos();var preview=new Vec3(b.readDouble(),b.readDouble(),b.readDouble());
                    var target=b.readBoolean()?b.readBlockPos():null;return new Handle(v.token(),RealtyBuild.displayOffer(center,world.dimension(),v.limits(),preview),target);})));
    }
    private static CompletableFuture<Boolean> upload(byte[] raw,Begun v,int offset,BooleanSupplier live){
        if(!live.getAsBoolean())return CompletableFuture.failedFuture(new CancellationException());
        if(offset==raw.length)return CompletableFuture.completedFuture(true);
        int n=Math.min(raw.length-offset,RealtyGridTransfer.CHUNK);
        return request(RealtyMultiplayer.Op.CHUNK,b->{b.writeUUID(v.token());b.writeVarInt(offset);b.writeBytes(raw,offset,n);},b->true)
            .thenCompose(done->upload(raw,v,offset+n,live));
    }
    static CompletableFuture<Survey> quote(UUID id,RealtyMultiplayer.Placement pose){return request(RealtyMultiplayer.Op.QUOTE,
        b->{b.writeUUID(id);pose.write(b);},b->{var t=b.readUUID();boolean afford=b.readBoolean(),blocked=b.readBoolean();
            var q=RealtyWireView.quote(b);int count=b.readInt();var result=new Survey(t,q,afford,blocked,RealtyWireView.blocker(b),count,RealtySpeedSnapshot.read(b));
            if(b.isReadable())throw new IllegalArgumentException("Trailing realty speed snapshot");return result;});}
    static CompletableFuture<RealtyBuild.Result> start(UUID id,UUID ticket){return request(RealtyMultiplayer.Op.START,b->{b.writeUUID(id);b.writeUUID(ticket);},
        b->new RealtyBuild.Result(b.readBoolean(),b.readUtf(64),b.readVarInt(),b.readVarInt()));}
    static void end(UUID id){request(RealtyMultiplayer.Op.END,b->b.writeUUID(id),b->true);}
}
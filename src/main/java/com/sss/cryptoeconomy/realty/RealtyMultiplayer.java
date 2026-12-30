package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.*;
import com.sss.cryptoexchange.economy.*;
import io.netty.buffer.Unpooled;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Session-scoped Forge service: requests are intents, not wallet totals or world edits. */
@net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID)
public final class RealtyMultiplayer {
    enum Op { ACCESS,BALANCE,BEGIN,CHUNK,SEAL,QUOTE,START,END,HOME,MATERIALS,CARD,MATPAGE }
    record Req(UUID id,Op op,byte[] body) implements CustomPacketPayload {
        static final Type<Req> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CryptoEconomy.ID,"realty_request"));
        @Override public Type<Req> type(){return TYPE;}
        void write(FriendlyByteBuf b){b.writeUUID(id);b.writeEnum(op);b.writeByteArray(body);}
        static Req read(FriendlyByteBuf b){var v=new Req(b.readUUID(),b.readEnum(Op.class),b.readByteArray(CLIENT_MAX));if(b.isReadable())throw new IllegalArgumentException("Trailing realty request");return v;}
    }
    record Reply(UUID id,boolean ok,byte[] body) implements CustomPacketPayload {
        static final Type<Reply> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CryptoEconomy.ID,"realty_reply"));
        @Override public Type<Reply> type(){return TYPE;}
        void write(FriendlyByteBuf b){b.writeUUID(id);b.writeBoolean(ok);b.writeByteArray(body);}
        static Reply read(FriendlyByteBuf b){var v=new Reply(b.readUUID(),b.readBoolean(),b.readByteArray(SERVER_MAX));if(b.isReadable())throw new IllegalArgumentException("Trailing realty reply");return v;}
    }
    record Placement(BlockPos origin,int turns,boolean mirror,RealtySpeed speed,boolean replace,boolean full,Set<ResourceLocation> hidden) {
        void write(FriendlyByteBuf b){b.writeBlockPos(origin);b.writeByte(turns);b.writeBoolean(mirror);b.writeEnum(speed);b.writeBoolean(replace);b.writeBoolean(full);
            b.writeVarInt(hidden.size());for(var k:hidden)b.writeUtf(k.toString(),180);}
        static Placement read(FriendlyByteBuf b){
            var origin=b.readBlockPos();int turn=b.readUnsignedByte();if(turn>3)throw new IllegalArgumentException();
            boolean mirror=b.readBoolean();var speed=b.readEnum(RealtySpeed.class);boolean replace=b.readBoolean(),full=b.readBoolean();
            int n=between(b.readVarInt(),0,1024);var hidden=new HashSet<ResourceLocation>();for(int i=0;i<n;i++)hidden.add(ResourceLocation.parse(b.readUtf(180)));
            return new Placement(origin,turn,mirror,speed,replace,full,Set.copyOf(hidden));}
    }
    private static final String V="4";
    static final ExecutorService IMPORT=new ThreadPoolExecutor(1,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(4),r->{Thread t=new Thread(r,"Eco realty grid");t.setDaemon(true);return t;});
    private static final Map<ServerPlayer,State> ACTIVE=new WeakHashMap<>();
    private static final Map<ServerPlayer,int[]> CLOCK=new WeakHashMap<>();
    static final int CLIENT_MAX=30000,SERVER_MAX=900000;
    static final record Prepared(Placement pose,List<LitematicReader.Cell> cells,List<BlockPos> air,RealtyQuote.Quote quote,UUID ticket){}
    static final class State {
        final LaptopOrigin laptop;final UUID token=UUID.randomUUID();final String title;
        RealtyBuild.Offer offer;byte[] compressed;int received,expires;volatile int revision;boolean loading,starting;
        LitematicReader.Blueprint source;Prepared prepared,previous;UUID page;List<RealtyPlacementData.MaterialRow> rows=List.of();volatile boolean live=true;
        State(LaptopOrigin l,RealtyBuild.Offer o,int size,String name,int now){laptop=l;offer=o;compressed=new byte[size];title=name;expires=now+1200;}
    }
    static boolean occupies(State s){return s!=null&&(s.source!=null||s.compressed!=null||s.loading);}
    static int between(int x,int a,int b){if(x<a||x>b)throw new IllegalArgumentException("Invalid realty limit");return x;}
    static FriendlyByteBuf read(byte[] b){return new FriendlyByteBuf(Unpooled.wrappedBuffer(b));}
    static byte[] bytes(Consumer<FriendlyByteBuf> out,int max){var b=new FriendlyByteBuf(Unpooled.buffer(256,max));try{out.accept(b);byte[] v=new byte[b.readableBytes()];b.readBytes(v);return v;}finally{b.release();}}
    public static void init(IEventBus modBus){modBus.addListener(RealtyMultiplayer::register);}
    private static void register(RegisterPayloadHandlersEvent e){
        var registrar=e.registrar(V);
        registrar.playToServer(Req.TYPE,StreamCodec.ofMember(Req::write,Req::read),(m,c)->{
            if(c.player() instanceof ServerPlayer player)request(player,m);
        });
        registrar.playToClient(Reply.TYPE,StreamCodec.ofMember(Reply::write,Reply::read),(m,c)->RealtyRemoteClient.receive(m));
    }
    static void sendRequest(Req request){PacketDistributor.sendToServer(request);}
    static void send(ServerPlayer p,UUID id,Consumer<FriendlyByteBuf> out){
        if(p.server.getPlayerList().getPlayer(p.getUUID())!=p)return;
        try{PacketDistributor.sendToPlayer(p,new Reply(id,out!=null,out==null?new byte[0]:bytes(out,SERVER_MAX)));}
        catch(RuntimeException fail){
            DiagnosticProbe.reject("realty","transport_reply","encode_or_send_failed");
            if(out!=null)send(p,id,null);
        }
    }
    static boolean mayUseOrders(ServerPlayer p){
        if(!RealtyAccess.supported(p)||!p.isAlive()||p.isSpectator()||!RealtyAccessSettings.appEnabled())return false;
        if(LaptopOrigin.captureRealty(p)!=null)return true;
        var s=ACTIVE.get(p);return s!=null&&s.live&&s.laptop.valid(p)&&p.containerMenu==p.inventoryMenu;
    }
    static void limits(FriendlyByteBuf b,RealtyLimits l){b.writeVarInt(l.changes());b.writeVarInt(l.scanCells());b.writeVarInt(l.schemeCells());
        b.writeVarLong(l.compressedBytes());b.writeVarLong(l.decodedBytes());b.writeVarInt(l.radius());}
    static RealtyLimits limits(FriendlyByteBuf b){return new RealtyLimits(b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarLong(),b.readVarLong(),b.readVarInt());}
    private static boolean throttle(ServerPlayer p,Op op){
        int[] times=CLOCK.computeIfAbsent(p,k->{int[] t=new int[Op.values().length+2];Arrays.fill(t,-10000);return t;});
        int tick=p.server.getTickCount();int idx=Op.values().length;if(times[idx]!=tick){times[idx]=tick;times[idx+1]=0;}if(++times[idx+1]>32)return true;
        int interval=switch(op){case BEGIN->20;case ACCESS,BALANCE->4;case MATERIALS->3;case QUOTE,CARD->1; default->0;};
        if(tick-times[op.ordinal()]<interval)return true;times[op.ordinal()]=tick;return false;
    }
    private static void request(ServerPlayer p,Req m){
        if(p==null)return;var b=read(m.body);
        try{
            if(throttle(p,m.op)){
                if(m.op==Op.BEGIN||m.op==Op.CHUNK||m.op==Op.SEAL||m.op==Op.START)
                    DiagnosticProbe.reject("realty","transport_"+m.op.name().toLowerCase(java.util.Locale.ROOT),"rate_limit");
                send(p,m.id,null);return;
            }
            if(!RealtyAccess.supported(p)||!RealtyAccessSettings.appEnabled()||!p.isAlive()||p.isSpectator())throw new IllegalArgumentException();
            var existing=ACTIVE.get(p);
            switch(m.op){
            case ACCESS->{
                if(!mayUseOrders(p))throw new IllegalStateException();boolean buy=b.readBoolean();long price=b.readLong();UUID displayedTeam=b.readBoolean()?b.readUUID():null;
                if(b.isReadable())throw new IllegalArgumentException("Trailing Realty access request");
                var result=buy?RealtyAccess.confirm(p,price,displayedTeam):new RealtyAccess.Result("",RealtyAccess.status(p));var s=result.status();
                boolean orders=!s.unlocked()&&!RealtyBuild.orders(p).isEmpty();
                send(p,m.id,o->{o.writeBoolean(s.available());o.writeBoolean(s.unlocked());o.writeUtf(s.balanceCents().toString(),64);
                    o.writeLong(s.priceCents());o.writeBoolean(s.fundingTeam()!=null);if(s.fundingTeam()!=null)o.writeUUID(s.fundingTeam());o.writeBoolean(orders);o.writeUtf(result.code(),64);limits(o,RealtyLimits.snapshot());});}
            case BALANCE->{if(!mayUseOrders(p))throw new IllegalStateException();if(existing!=null)existing.expires=p.server.getTickCount()+2400;var v=GameWallet.balance(p.server,p.getUUID());send(p,m.id,o->{o.writeUtf(v.toString(),64);limits(o,RealtyLimits.snapshot());});}
            case HOME->{if(existing!=null){remove(p);existing.laptop.reopenAfterRealty(p);}send(p,m.id,o->{});}
            case BEGIN->{
                var origin=LaptopOrigin.captureRealty(p);if(origin==null&&existing!=null&&mayUseOrders(p))origin=existing.laptop;
                if(origin==null||(existing!=null&&existing.starting))throw new IllegalStateException();
                String title=RealtyBuild.cleanName(b.readUtf(96));int size=between(b.readVarInt(),1,RealtyGridTransfer.limit(RealtyLimits.snapshot()));
                // Both uploaded and inflated plans are globally bounded. No client-controlled file writes.
                if(ACTIVE.values().stream().filter(RealtyMultiplayer::occupies).count()-(occupies(existing)?1:0)>=RealtyGridTransfer.MAX_SESSIONS)throw new IllegalStateException();
                remove(p);var offer=RealtyBuild.beginOffer(p,origin.realtyPreviewCenter(p.position()));if(offer==null)throw new IllegalStateException();offer.remoteOrigin=origin;
                var s=new State(origin,offer,size,title,p.server.getTickCount());ACTIVE.put(p,s);send(p,m.id,o->{o.writeUUID(s.token);limits(o,offer.limits);});}
            case CARD->{if(!mayUseOrders(p))throw new IllegalStateException();RealtyRemoteCards.answer(p,b,o->send(p,m.id,o));}
            default->{
                var s=existing;if(s==null||!b.readUUID().equals(s.token)||!s.live||!s.offer.dimension.equals(p.level().dimension())
                        ||!(p.containerMenu==p.inventoryMenu||LaptopOrigin.captureRealty(p)==s.laptop)||!s.laptop.previewValid(p)
                        ||!RealtyPlacementRange.withinPreviewTravel(s.offer.previewCenter,p.position()))throw new IllegalStateException();
                s.expires=p.server.getTickCount()+2400;
                switch(m.op){
                    case CHUNK->{int offset=b.readVarInt();int n=b.readableBytes();if(s.loading||s.compressed==null||n<1||n>RealtyGridTransfer.CHUNK
                            ||offset!=s.received||n>s.compressed.length-offset)throw new IllegalArgumentException();
                        b.readBytes(s.compressed,offset,n);s.received+=n;send(p,m.id,o->{});}
                    case SEAL->{if(s.loading||s.compressed==null||s.received!=s.compressed.length)throw new IllegalStateException();s.loading=true;
                        var raw=s.compressed;s.compressed=null;var limits=s.offer.limits;
                        RealtyImportTasks.submit(()->{try{return RealtyGridTransfer.decode(raw,s.title,limits);}catch(IOException e){throw new CompletionException(e);}},IMPORT)
                            .whenComplete((bp,f)->p.server.execute(()->{
                                if(ACTIVE.get(p)!=s||!s.live)return;
                                s.loading=false;var offer=f==null&&s.laptop.valid(p)?RealtyBuild.bindOriginal(p,s.offer,bp):null;
                                if(offer==null){
                                    DiagnosticProbe.reject("realty","transport_seal",f!=null?"grid_decode_failed":"grid_bind_refused");
                                    remove(p);send(p,m.id,null);return;
                                }s.offer=offer;s.source=bp;
                                send(p,m.id,o->{o.writeBlockPos(offer.range.center());o.writeDouble(offer.previewCenter.x);o.writeDouble(offer.previewCenter.y);o.writeDouble(offer.previewCenter.z);
                                    var target=s.laptop.realtyPlacementAnchor();o.writeBoolean(target!=null);if(target!=null)o.writeBlockPos(target);});
                            }));}
                    case MATPAGE->{if(s.page==null||!s.page.equals(b.readUUID())||s.source==null||!RealtyBuild.currentOffer(p,s.offer))throw new IllegalStateException();
                        int from=between(b.readVarInt(),0,s.rows.size()-1);send(p,m.id,o->RealtyPlacementData.page(o,s.rows,from));}
                    case END->{if(s.starting)throw new IllegalStateException();s.revision++;s.prepared=s.previous=null;s.rows=List.of();s.page=null;s.source=null;s.compressed=null;
                        RealtyBuild.endOffer(p,s.offer);send(p,m.id,o->{});}
                    case QUOTE,MATERIALS->{if(s.source==null||s.starting||!RealtyBuild.currentOffer(p,s.offer))throw new IllegalStateException();
                        var pose=Placement.read(b);if(!s.offer.range.contains(pose.origin))throw new IllegalStateException();
                        survey(p,m,s,pose);}
                    case START->{UUID ticket=b.readUUID();var prep=s.prepared!=null&&ticket.equals(s.prepared.ticket)?s.prepared:s.previous;
                        if(prep==null||!ticket.equals(prep.ticket)||s.starting||!RealtyBuild.currentOffer(p,s.offer))throw new IllegalStateException();
                        s.starting=true;s.revision++;s.prepared=s.previous=null;var pose=prep.pose;var cells=prep.cells;var air=prep.air;
                        CompletableFuture<RealtyBuild.Result> future;try{future=RealtyLargePreflight.large(cells.size(),air.size(),pose.full)
                                ?RealtyLargePreflight.start(p,s.offer,pose.origin,ticket,cells,pose.speed,pose.replace,pose.full,air,prep.quote,s.title,()->s.live)
                                :CompletableFuture.completedFuture(RealtyBuild.start(p,s.offer,pose.origin,ticket,cells,pose.speed,pose.replace,pose.full,air,prep.quote,s.title));}catch(RuntimeException failed){s.starting=false;throw failed;}
                        future.whenComplete((v,e)->p.server.execute(()->{s.starting=false;if(e!=null||v==null){
                            DiagnosticProbe.reject("realty","transport_start","build_execution_failed");send(p,m.id,null);
                        }else{
                            send(p,m.id,o->{o.writeBoolean(v.accepted());o.writeUtf(v.code(),64);o.writeVarInt(v.placed());o.writeVarInt(v.blocks());});if(v.accepted())remove(p);}}));}
                    default->throw new IllegalArgumentException();
                }
            }}
        }catch(RuntimeException invalid){
            DiagnosticProbe.reject("realty","transport_"+m.op.name().toLowerCase(java.util.Locale.ROOT),
                    invalid instanceof IllegalArgumentException?"malformed_or_out_of_range":
                        invalid instanceof IllegalStateException?"invalid_session_or_phase":"request_failed");
            send(p,m.id,null);
        }finally{b.release();}
    }
    private static void survey(ServerPlayer p,Req m,State s,Placement pose){
        if(s.loading){send(p,m.id,null);return;}
        int revision=++s.revision;var source=s.source;
        var selected=pose.hidden.isEmpty()?CompletableFuture.completedFuture(source):CompletableFuture.supplyAsync(()->source.visibleSolids(pose.hidden,()->s.live&&s.revision==revision),IMPORT);
        selected.whenComplete((visible,e)->p.server.execute(()->{
            if(e!=null||!s.live||revision!=s.revision||!RealtyBuild.currentOffer(p,s.offer)){
                if(e!=null)DiagnosticProbe.reject("realty","transport_survey","geometry_filter_failed");
                send(p,m.id,null);return;
            }
            try{
                var cells=RealtyPose.transform(visible,pose.origin,pose.turns,pose.mirror);
                var air=pose.full?RealtyPose.transformAir(source,pose.origin,pose.turns,pose.mirror):List.<BlockPos>of();
                var f=RealtyLargePreflight.large(cells.size(),air.size(),pose.full)
                    ?RealtyLargePreflight.quote(p,s.offer,pose.origin,cells,pose.speed,pose.replace,pose.full,air,()->s.live&&s.revision==revision)
                    :CompletableFuture.completedFuture(RealtyBuild.preflight(p,s.offer,pose.origin,cells,pose.speed,pose.replace,pose.full,air));
                f.whenComplete((v,error)->p.server.execute(()->{
                    if(error!=null||v==null||!s.live||revision!=s.revision||!RealtyBuild.currentOffer(p,s.offer)){
                        if(error!=null||v==null)DiagnosticProbe.reject("realty","transport_survey","preflight_failed");
                        send(p,m.id,null);return;
                    }
                    try{
                        var q=v.quote();if(m.op==Op.MATERIALS){RealtyPlacementData.answer(p,s,pose,q,v,b->send(p,m.id,b));return;}
                        var token=UUID.randomUUID();var funds=RealtySpeedSnapshot.balance(p);boolean afford=RealtySpeedSnapshot.affordability(funds,q.total())==RealtySpeedSnapshot.ENOUGH;
                        var speedSnapshot=RealtySpeedSnapshot.placement(q,funds,RealtySpeed.perk(p));
                        s.previous=s.prepared!=null&&s.prepared.pose.equals(pose)?s.prepared:null;
                        s.prepared=!v.blocked()&&afford&&q.blocks()>0&&q.unavailable().isEmpty()?new Prepared(pose,cells,air,q,token):null;
                        if(s.prepared==null)s.previous=null;
                        send(p,m.id,b->{b.writeUUID(token);b.writeBoolean(afford);b.writeBoolean(v.blocked());RealtyWireView.quote(b,q);RealtyWireView.blocker(b,v.blocker());RealtySpeedSnapshot.write(b,speedSnapshot);});
                    }catch(RuntimeException bad){DiagnosticProbe.reject("realty","transport_survey","reply_build_failed");send(p,m.id,null);}
                }));
            }catch(RuntimeException bad){DiagnosticProbe.reject("realty","transport_survey","geometry_or_preflight_failed");send(p,m.id,null);}
        }));
    }
    private static void remove(ServerPlayer p){var s=ACTIVE.remove(p);if(s!=null){s.live=false;RealtyBuild.endOffer(p,s.offer);}}
    @net.neoforged.bus.api.SubscribeEvent public static void logout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e){
        if(e.getEntity() instanceof ServerPlayer p){remove(p);CLOCK.remove(p);}}
    @net.neoforged.bus.api.SubscribeEvent public static void stopping(net.neoforged.neoforge.event.server.ServerStoppingEvent e){
        for(var p:List.copyOf(ACTIVE.keySet()))if(p.server==e.getServer())remove(p);
        CLOCK.keySet().removeIf(p->p.server==e.getServer());
    }
    @net.neoforged.bus.api.SubscribeEvent public static void upkeep(net.neoforged.neoforge.event.tick.ServerTickEvent.Post e){
        if(e.getServer().getTickCount()%20!=0)return;
        for(var p:List.copyOf(ACTIVE.keySet()))if(p.server==e.getServer()){var s=ACTIVE.get(p);
            if(s!=null&&!s.starting&&(p.isRemoved()||p.server.getTickCount()-s.expires>=0)){remove(p);}}}
}
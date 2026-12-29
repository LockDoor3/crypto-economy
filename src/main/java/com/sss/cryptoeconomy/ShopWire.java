package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Session-scoped shop traffic. Requests contain no client prices, stack NBT or recipient. */
final class ShopWire {
    private enum NetworkDirection { PLAY_TO_CLIENT, PLAY_TO_SERVER }
    private record Envelope<T>(CustomPacketPayload.Type<Envelope<T>> type,T body) implements CustomPacketPayload {}
    private static final class Channel {
        PayloadRegistrar registrar;
        private final Map<Class<?>,CustomPacketPayload.Type<?>> types=new HashMap<>();
        <T> Builder<T> messageBuilder(Class<T> cls,int id,NetworkDirection direction){return new Builder<>(cls,id,direction);}
        @SuppressWarnings("unchecked") private <T> Envelope<T> wrap(T body){
            var type=(CustomPacketPayload.Type<Envelope<T>>)types.get(body.getClass());
            if(type==null)throw new IllegalStateException("Unregistered shop payload");
            return new Envelope<>(type,body);
        }
        <T> void sendToServer(T body){net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(wrap(body));}
        <T> void send(ServerPlayer player,T body){PacketDistributor.sendToPlayer(player,wrap(body));}
        private final class Builder<T>{
            final Class<T> cls; final int id; final NetworkDirection direction;
            BiConsumer<T,RegistryFriendlyByteBuf> encoder; Function<RegistryFriendlyByteBuf,T> decoder; BiConsumer<T,IPayloadContext> handler;
            Builder(Class<T> cls,int id,NetworkDirection direction){this.cls=cls;this.id=id;this.direction=direction;}
            Builder<T> encoder(BiConsumer<T,RegistryFriendlyByteBuf> v){encoder=v;return this;}
            Builder<T> decoder(Function<RegistryFriendlyByteBuf,T> v){decoder=v;return this;}
            Builder<T> consumerMainThread(BiConsumer<T,IPayloadContext> v){handler=v;return this;}
            void add(){
                var type=new CustomPacketPayload.Type<Envelope<T>>(Identifier.fromNamespaceAndPath(CryptoEconomy.ID,"shop/"+id));
                if(types.putIfAbsent(cls,type)!=null)throw new IllegalStateException("Duplicate shop payload");
                StreamCodec<RegistryFriendlyByteBuf,Envelope<T>> codec=StreamCodec.of((buf,payload)->encoder.accept(payload.body(),buf),buf->new Envelope<>(type,decoder.apply(buf)));
                if(direction==NetworkDirection.PLAY_TO_SERVER)registrar.playToServer(type,codec,(payload,context)->handler.accept(payload.body(),context));
                else registrar.playToClient(type,codec,(payload,context)->handler.accept(payload.body(),context));
            }
        }
    }
    static final int CHUNK=64;
    // The HUD request now toggles an owner-scoped balance subscription.
    private static final String VERSION="20";
    private static final Channel NET=new Channel();
    private record Offers(int menu,UUID session,int start,List<LaptopCatalog.Offer> entries,long learnedMask){}
    private static final int PRICE_SNAPSHOT=-1;
    private static final java.util.Set<ServerPlayer> PRICE_SENT=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
    private record PriceRequest(){}
    private record PriceInvalidated(){}
    private record HudRequest(boolean watch,int generation){}
    private record HudBalance(int generation,java.math.BigDecimal amount){}
    private static final java.util.Map<ServerPlayer,Integer> LAST_HUD=new java.util.WeakHashMap<>();
    private record Balance(int menu,UUID session,BigInteger value){}
    private record Buy(int menu,UUID session,int sequence,int offer,int quantity){}
    private record Study(int menu,UUID session,int sequence,LaptopMenu.StudyQuote quote,boolean withStack){}
    private record Studied(int menu,UUID session,int offer){}
    private record ResearchMask(int menu,UUID session,int start,int count,long mask){}
    private record Deposit(int menu,UUID session,int sequence,int offer,int observed,int quantity,int generation){}
    private record AutoToggle(int menu,UUID session,int sequence,boolean enabled){}
    private record AutoState(int menu,UUID session,boolean enabled){}
    private record DepositGeneration(int menu,UUID session,int generation){}
    private record StudyPrompt(int menu,UUID session,LaptopMenu.StudyQuote quote){}
    private record QuickInventorySale(int menu,UUID session,int sequence,int slot,int offer,int count,int stateId,int heldCount){}
    private record QuickInventorySweep(int menu,UUID session,int sequence,int slot,int firstSequence){}
    private record QuickBuy(int menu,UUID session,int sequence,int offer,boolean intoInventory){}

    private record QuickPurchaseReceipt(int menu,UUID session,int offer,int quantity){}
    private record CreditedSale(int menu,UUID session,UUID receipt,BigInteger cents){}
    private record MarketTrade(int menu,BlockPos position,BigInteger cents){}
    private record RealtyCompleted(UUID request,String name,long cents){}
    private record HistoryRequest(int menu,UUID session,int generation){}
    private record HistoryResponse(int menu,UUID session,int generation,ShopHistory.Result result){}
    private static final java.util.Map<ServerPlayer,Long> HISTORY_REQUESTS=new java.util.WeakHashMap<>();
    private static final java.util.Set<ServerPlayer> HISTORY_PENDING=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());


    /** The catalogue's positive cents are exact and use one canonical wire representation. */
    static final class OfferPriceCodec {
        private OfferPriceCodec(){}

        static void write(FriendlyByteBuf buf,BigInteger cents){
            if(!ShopPriceLimits.valid(cents))throw new IllegalArgumentException("Invalid shop offer price");
            buf.writeUtf(cents.toString(),ShopPriceLimits.CANONICAL_MAX_DIGITS);
        }

        static BigInteger read(FriendlyByteBuf buf){
            var cents=ShopPriceLimits.parseCanonical(buf.readUtf(ShopPriceLimits.CANONICAL_MAX_DIGITS));
            if(cents==null)throw new IllegalArgumentException("Invalid shop offer price");
            return cents;
        }
    }

    static void init(IEventBus bus){bus.addListener(ShopWire::register);}
    private static void register(RegisterPayloadHandlersEvent event){
        NET.registrar=event.registrar(VERSION);
        NET.messageBuilder(Offers.class,0,NetworkDirection.PLAY_TO_CLIENT)
                .encoder((r,b)->{
                    b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeVarInt(r.start());
                    b.writeVarInt(r.entries().size());b.writeLong(r.learnedMask());
                    for(var row:r.entries()){ItemStack.OPTIONAL_STREAM_CODEC.encode(b,row.stack());OfferPriceCodec.write(b,row.cents());}
                })
                .decoder(b->{
                    int menu=b.readVarInt();UUID session=b.readUUID();
                    int start=b.readVarInt(),count=b.readVarInt();
                    if(start<0||count<1||count>CHUNK)throw new IllegalArgumentException("Invalid shop chunk");
                    long learnedMask=b.readLong();
                    var entries=new ArrayList<LaptopCatalog.Offer>(count);
                    for(int i=0;i<count;i++){
                        var stack=ItemStack.OPTIONAL_STREAM_CODEC.decode(b);var cents=OfferPriceCodec.read(b);
                        if(stack.isEmpty())throw new IllegalArgumentException("Invalid shop offer");
                        entries.add(new LaptopCatalog.Offer(stack,cents));
                    }
                    return new Offers(menu,session,start,List.copyOf(entries),learnedMask);
                })
                .consumerMainThread((r,c)->Receive.offers(r)).add();
        NET.messageBuilder(Balance.class,1,NetworkDirection.PLAY_TO_CLIENT)
                .encoder((r,b)->{b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeUtf(r.value().toString(),32);})
                .decoder(b->new Balance(b.readVarInt(),b.readUUID(),new BigInteger(b.readUtf(32))))
                .consumerMainThread((r,c)->Receive.balance(r)).add();
        NET.messageBuilder(Buy.class,2,NetworkDirection.PLAY_TO_SERVER)
                .encoder((r,b)->{
                    b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeVarInt(r.sequence());
                    b.writeVarInt(r.offer());b.writeVarInt(r.quantity());
                })
                .decoder(b->new Buy(b.readVarInt(),b.readUUID(),b.readVarInt(),b.readVarInt(),b.readVarInt()))
                .consumerMainThread((r,c)->{
                    if(!(c.player() instanceof ServerPlayer player))return;
                    if(player!=null&&player.containerMenu instanceof LaptopMenu menu&&menu.containerId==r.menu())
                        menu.acceptPurchase(player,r.session(),r.sequence(),r.offer(),r.quantity());
                }).add();
        NET.messageBuilder(Study.class,3,NetworkDirection.PLAY_TO_SERVER)
                .encoder((r,b)->{
                    b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeVarInt(r.sequence());writeQuote(b,r.quote());b.writeBoolean(r.withStack());
                })
                .decoder(b->new Study(b.readVarInt(),b.readUUID(),b.readVarInt(),readQuote(b),b.readBoolean()))
                .consumerMainThread((r,c)->{
                    if(!(c.player() instanceof ServerPlayer player))return;
                    if(player!=null&&player.containerMenu instanceof LaptopMenu menu&&menu.containerId==r.menu())
                        menu.acceptStudy(player,r.session(),r.sequence(),r.quote(),r.withStack());
                }).add();
        NET.messageBuilder(Studied.class,4,NetworkDirection.PLAY_TO_CLIENT)
                .encoder((r,b)->{b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeVarInt(r.offer());})
                .decoder(b->new Studied(b.readVarInt(),b.readUUID(),b.readVarInt()))
                .consumerMainThread((r,c)->Receive.studied(r)).add();
        NET.messageBuilder(ResearchMask.class,24,NetworkDirection.PLAY_TO_CLIENT)
                .encoder((r,b)->{b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeVarInt(r.start());b.writeVarInt(r.count());b.writeLong(r.mask());})
                .decoder(b->{int menu=b.readVarInt();UUID session=b.readUUID();int start=b.readVarInt(),count=b.readVarInt();long mask=b.readLong();
                    if(start<0||count<1||count>CHUNK)throw new IllegalArgumentException("Invalid research mask");
                    return new ResearchMask(menu,session,start,count,mask);})
                .consumerMainThread((r,c)->Receive.researchMask(r)).add();
        NET.messageBuilder(Deposit.class,5,NetworkDirection.PLAY_TO_SERVER)
                .encoder((r,b)->{
                    b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeVarInt(r.sequence());b.writeVarInt(r.offer());
                    b.writeVarInt(r.observed());b.writeVarInt(r.quantity());b.writeInt(r.generation());
                })
                .decoder(b->new Deposit(b.readVarInt(),b.readUUID(),b.readVarInt(),b.readVarInt(),
                        b.readVarInt(),b.readVarInt(),b.readInt()))
                .consumerMainThread((r,c)->{
                    if(!(c.player() instanceof ServerPlayer player))return;
                    if(player!=null&&player.containerMenu instanceof LaptopMenu menu&&menu.containerId==r.menu())
                        menu.acceptDeposit(player,r.session(),r.sequence(),r.offer(),r.observed(),r.quantity(),r.generation());
                }).add();
        NET.messageBuilder(AutoToggle.class,6,NetworkDirection.PLAY_TO_SERVER)
                .encoder((r,b)->{b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeVarInt(r.sequence());b.writeBoolean(r.enabled());})
                .decoder(b->new AutoToggle(b.readVarInt(),b.readUUID(),b.readVarInt(),b.readBoolean()))
                .consumerMainThread((r,c)->{
                    if(!(c.player() instanceof ServerPlayer player))return;
                    if(player!=null&&player.containerMenu instanceof LaptopMenu menu&&menu.containerId==r.menu())
                        menu.setAutoDeposit(player,r.session(),r.sequence(),r.enabled());
                }).add();
        NET.messageBuilder(AutoState.class,7,NetworkDirection.PLAY_TO_CLIENT)
                .encoder((r,b)->{b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeBoolean(r.enabled());})
                .decoder(b->new AutoState(b.readVarInt(),b.readUUID(),b.readBoolean()))
                .consumerMainThread((r,c)->Receive.auto(r)).add();
        NET.messageBuilder(DepositGeneration.class,8,NetworkDirection.PLAY_TO_CLIENT)
                .encoder((r,b)->{b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeInt(r.generation());})
                .decoder(b->new DepositGeneration(b.readVarInt(),b.readUUID(),b.readInt()))
                .consumerMainThread((r,c)->Receive.generation(r)).add();
        NET.messageBuilder(StudyPrompt.class,9,NetworkDirection.PLAY_TO_CLIENT)
                .encoder((r,b)->{b.writeVarInt(r.menu());b.writeUUID(r.session());writeQuote(b,r.quote());})
                .decoder(b->new StudyPrompt(b.readVarInt(),b.readUUID(),readQuote(b)))
                .consumerMainThread((r,c)->Receive.prompt(r)).add();
        NET.messageBuilder(QuickBuy.class,10,NetworkDirection.PLAY_TO_SERVER)
                .encoder((r,b)->{b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeVarInt(r.sequence());
                    b.writeVarInt(r.offer());b.writeBoolean(r.intoInventory());})
                .decoder(b->new QuickBuy(b.readVarInt(),b.readUUID(),b.readVarInt(),b.readVarInt(),b.readBoolean()))
                .consumerMainThread((r,c)->{
                    if(!(c.player() instanceof ServerPlayer player))return;
                    if(player!=null&&player.containerMenu instanceof LaptopMenu menu&&menu.containerId==r.menu())
                        menu.acceptQuickPurchase(player,r.session(),r.sequence(),r.offer(),r.intoInventory());
                }).add();
        NET.messageBuilder(QuickPurchaseReceipt.class,11,NetworkDirection.PLAY_TO_CLIENT)
                .encoder((r,b)->{b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeVarInt(r.offer());b.writeVarInt(r.quantity());})
                .decoder(b->new QuickPurchaseReceipt(b.readVarInt(),b.readUUID(),b.readVarInt(),b.readVarInt()))
                .consumerMainThread((r,c)->Receive.bought(r)).add();
        NET.messageBuilder(CreditedSale.class,12,NetworkDirection.PLAY_TO_CLIENT)
                .encoder((r,b)->{b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeUUID(r.receipt());
                    b.writeUtf(r.cents().toString(),32);})
                .decoder(b->new CreditedSale(b.readVarInt(),b.readUUID(),b.readUUID(),new BigInteger(b.readUtf(32))))
                .consumerMainThread((r,c)->Receive.sale(r)).add();
        NET.messageBuilder(MarketTrade.class,20,NetworkDirection.PLAY_TO_CLIENT)
                .encoder((r,b)->{b.writeVarInt(r.menu());b.writeBlockPos(r.position());b.writeUtf(r.cents().toString(),32);})
                .decoder(b->new MarketTrade(b.readVarInt(),b.readBlockPos(),new BigInteger(b.readUtf(32))))
                .consumerMainThread((r,c)->Receive.marketTrade(r)).add();
        NET.messageBuilder(QuickInventorySale.class,17,NetworkDirection.PLAY_TO_SERVER)
                .encoder((r,b)->{b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeVarInt(r.sequence());
                    b.writeVarInt(r.slot());b.writeVarInt(r.offer());b.writeVarInt(r.count());b.writeVarInt(r.stateId());b.writeVarInt(r.heldCount());})
                .decoder(b->new QuickInventorySale(b.readVarInt(),b.readUUID(),b.readVarInt(),b.readVarInt(),
                    b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readVarInt()))
                .consumerMainThread((r,c)->{
                    if(!(c.player() instanceof ServerPlayer player))return;
                    if(player!=null&&player.containerMenu instanceof LaptopMenu menu&&menu.containerId==r.menu())
                        menu.acceptQuickInventorySale(player,r.session(),r.sequence(),r.slot(),r.offer(),r.count(),r.stateId(),r.heldCount());
                }).add();
        NET.messageBuilder(QuickInventorySweep.class,18,NetworkDirection.PLAY_TO_SERVER)
                .encoder((r,b)->{b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeVarInt(r.sequence());
                    b.writeVarInt(r.slot());b.writeVarInt(r.firstSequence());})
                .decoder(b->new QuickInventorySweep(b.readVarInt(),b.readUUID(),b.readVarInt(),b.readVarInt(),b.readVarInt()))
                .consumerMainThread((r,c)->{
                    if(!(c.player() instanceof ServerPlayer player))return;
                    if(player!=null&&player.containerMenu instanceof LaptopMenu menu&&menu.containerId==r.menu())
                        menu.acceptQuickInventorySweep(player,r.session(),r.sequence(),r.slot(),r.firstSequence());
                }).add();
        NET.messageBuilder(HudRequest.class,15,NetworkDirection.PLAY_TO_SERVER)
                .encoder((r,b)->{b.writeBoolean(r.watch());b.writeVarInt(r.generation());}).decoder(b->new HudRequest(b.readBoolean(),b.readVarInt()))
                .consumerMainThread((r,c)->{
                    if(!(c.player() instanceof ServerPlayer player))return;
                    if(player==null)return;
                    if(r.watch()){
                        if(player.tickCount-LAST_HUD.getOrDefault(player,-20)<15)return;
                        LAST_HUD.put(player,player.tickCount);
                    }
                    var session=player.connection;
                    var server=player.level().getServer();
                    var id=player.getUUID();
                    com.sss.cryptoexchange.economy.GameWallet.watchHud(player,r.watch(),amount->{
                        var current=server.getPlayerList().getPlayer(id);
                        if(current!=null&&current.connection==session&&session.isAcceptingMessages())
                            NET.send(current,new HudBalance(r.generation(),amount));
                    });
                }).add();
        NET.messageBuilder(HudBalance.class,16,NetworkDirection.PLAY_TO_CLIENT)
                .encoder((r,b)->{b.writeVarInt(r.generation());b.writeUtf(r.amount().toPlainString(),40);})
                .decoder(b->new HudBalance(b.readVarInt(),new java.math.BigDecimal(b.readUtf(40))))
                .consumerMainThread((r,c)->HudBalanceOverlay.accept(r.generation(),r.amount())).add();
        NET.messageBuilder(PriceInvalidated.class,19,NetworkDirection.PLAY_TO_CLIENT)
                .encoder((r,b)->{}).decoder(b->new PriceInvalidated())
                .consumerMainThread((r,c)->Receive.invalidatePrices()).add();
        NET.messageBuilder(RealtyCompleted.class,21,NetworkDirection.PLAY_TO_CLIENT)
                .encoder((r,b)->{b.writeUUID(r.request());b.writeUtf(r.name(),192);b.writeVarLong(r.cents());})
                .decoder(b->new RealtyCompleted(b.readUUID(),b.readUtf(192),b.readVarLong()))
                .consumerMainThread((r,c)->Receive.realtyCompleted(r)).add();
        NET.messageBuilder(HistoryRequest.class,22,NetworkDirection.PLAY_TO_SERVER)
                .encoder((r,b)->{b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeVarInt(r.generation());})
                .decoder(b->new HistoryRequest(b.readVarInt(),b.readUUID(),b.readVarInt()))
                .consumerMainThread((r,c)->{
                    if(!(c.player() instanceof ServerPlayer player))return;
                    if(player!=null)handleHistory(player,r);
                }).add();
        NET.messageBuilder(HistoryResponse.class,23,NetworkDirection.PLAY_TO_CLIENT)
                .encoder((r,b)->{
                    b.writeVarInt(r.menu());b.writeUUID(r.session());b.writeVarInt(r.generation());
                    b.writeBoolean(r.result()!=null);
                    if(r.result()!=null){writeHistoryRows(b,r.result().purchases());writeHistoryRows(b,r.result().sales());b.writeBoolean(r.result().partial());}
                })
                .decoder(b->new HistoryResponse(b.readVarInt(),b.readUUID(),b.readVarInt(),b.readBoolean()
                        ?new ShopHistory.Result(readHistoryRows(b,true),readHistoryRows(b,false),b.readBoolean()):null))
                .consumerMainThread((r,c)->Receive.history(r)).add();
        NET.messageBuilder(PriceRequest.class,13,NetworkDirection.PLAY_TO_SERVER)
                .encoder((r,b)->{})
                .decoder(b->new PriceRequest())
                .consumerMainThread((r,c)->{
                    if(!(c.player() instanceof ServerPlayer player))return;
                    if(player!=null&&PRICE_SENT.add(player)){
                        var rows=LaptopCatalog.snapshot(player.level().getServer());
                        UUID token=UUID.randomUUID();
                        for(int start=0;start<rows.size();start+=CHUNK){
                            var chunk=rows.subList(start,Math.min(start+CHUNK,rows.size()));
                            long mask=0;
                            for(int i=0;i<chunk.size();i++)
                                if(ShopResearch.knows(player,chunk.get(i).stack()))mask|=1L<<i;
                            offers(player,PRICE_SNAPSHOT,token,start,chunk,mask);
                        }
                    }
                }).add();
    }

    static void requestHistory(int menu,UUID session,int generation){
        NET.sendToServer(new HistoryRequest(menu,session,generation));
    }

    private static void writeHistoryRows(FriendlyByteBuf b,List<ShopHistory.Row> rows){
        if(rows.size()>ShopHistory.LIMIT)throw new IllegalArgumentException("Invalid shop history size");
        b.writeVarInt(rows.size());
        for(var row:rows){
            b.writeUtf(row.item(),256);b.writeUtf(row.quantity().toString(),80);
            b.writeUtf(row.cents().toString(),80);b.writeLong(row.time());
        }
    }

    private static List<ShopHistory.Row> readHistoryRows(FriendlyByteBuf b,boolean purchase){
        int size=b.readVarInt();
        if(size<0||size>ShopHistory.LIMIT)throw new IllegalArgumentException("Invalid shop history size");
        var rows=new ArrayList<ShopHistory.Row>(size);
        for(int i=0;i<size;i++){
            String item=b.readUtf(256);String count=b.readUtf(80);
            String amount=b.readUtf(80);long time=b.readLong();
            if(item.isBlank()||!count.matches("[1-9][0-9]{0,79}")||!amount.matches("[1-9][0-9]{0,79}")||time<0)
                throw new IllegalArgumentException("Invalid shop history row");
            rows.add(new ShopHistory.Row(purchase,item,new BigInteger(count),new BigInteger(amount),time));
        }
        return List.copyOf(rows);
    }

    private static void sendHistory(ServerPlayer player,HistoryResponse response){NET.send(player,response);}

    private static void handleHistory(ServerPlayer player,HistoryRequest request){
        if(!(player.containerMenu instanceof LaptopMenu menu)||menu.containerId!=request.menu()
                ||!menu.activeHistory(player,request.session())||request.generation()<1)return;
        long now=System.nanoTime();
        Long last=HISTORY_REQUESTS.get(player);
        if(HISTORY_PENDING.contains(player)||(last!=null&&now-last<500_000_000L)){
            sendHistory(player,new HistoryResponse(request.menu(),request.session(),request.generation(),null));
            return;
        }
        HISTORY_REQUESTS.put(player,now);HISTORY_PENDING.add(player);
        var server=player.level().getServer();
        try{
            var details=ShopSaleHistory.historySnapshot(player);
            com.sss.cryptoexchange.economy.ShopWallet.historyAsync(server,player.getUUID(),details)
                    .whenComplete((result,error)->server.execute(()->{
                        HISTORY_PENDING.remove(player);
                        if(server.getPlayerList().getPlayer(player.getUUID())==player&&menu.activeHistory(player,request.session()))
                            sendHistory(player,new HistoryResponse(request.menu(),request.session(),request.generation(),error==null?result:null));
                    }));
        }catch(RuntimeException failure){
            HISTORY_PENDING.remove(player);
            sendHistory(player,new HistoryResponse(request.menu(),request.session(),request.generation(),null));
        }
    }

    static void quickInventorySale(int menu,UUID session,int sequence,int slot,int offer,int count,int stateId,int heldCount){
        NET.sendToServer(new QuickInventorySale(menu,session,sequence,slot,offer,count,stateId,heldCount));
    }

    static void quickInventorySweep(int menu,UUID session,int sequence,int slot,int firstSequence){
        NET.sendToServer(new QuickInventorySweep(menu,session,sequence,slot,firstSequence));
    }

    static void invalidatePriceSnapshot(ServerPlayer player){PRICE_SENT.remove(player);}

    /** The shop and inventory tooltips both snapshot item prices and this player's research. */
    static void invalidateShopSnapshot(ServerPlayer player){
        if(player.containerMenu instanceof LaptopMenu menu&&menu.shop)player.closeContainer();
        invalidatePriceSnapshot(player);
        NET.send(player,new PriceInvalidated());
    }

    static void invalidatePricesAfterManualChange(net.minecraft.server.MinecraftServer server){
        for(var player:server.getPlayerList().getPlayers())invalidateShopSnapshot(player);
    }

    static void requestPrices(){NET.sendToServer(new PriceRequest());}
    static void watchHudBalance(boolean enabled,int generation){NET.sendToServer(new HudRequest(enabled,generation));}

    static void quickPurchaseReceipt(ServerPlayer buyer,int menu,UUID session,int id,int quantity){
        NET.send(buyer,new QuickPurchaseReceipt(menu,session,id,quantity));
    }

    static void offers(ServerPlayer player,int menu,UUID session,int start,List<LaptopCatalog.Offer> rows,long learnedMask){
        NET.send(player,new Offers(menu,session,start,rows,learnedMask));
    }

    static void balance(ServerPlayer player,int menu,UUID session,BigInteger cents){
        NET.send(player,new Balance(menu,session,cents));
    }

    static void buy(int menu,UUID session,int sequence,int offer,int quantity){
        NET.sendToServer(new Buy(menu,session,sequence,offer,quantity));
    }

    static void quickBuy(int menu,UUID session,int sequence,int offer,boolean intoInventory){
        NET.sendToServer(new QuickBuy(menu,session,sequence,offer,intoInventory));
    }

    private static void writeQuote(net.minecraft.network.FriendlyByteBuf b,LaptopMenu.StudyQuote quote){
        b.writeVarInt(quote.offerId());b.writeBoolean(quote.deposit());b.writeVarInt(quote.observed());
        b.writeInt(quote.generation());b.writeUtf(quote.fee().toString(),32);
    }

    private static LaptopMenu.StudyQuote readQuote(net.minecraft.network.FriendlyByteBuf b){
        return new LaptopMenu.StudyQuote(b.readVarInt(),b.readBoolean(),b.readVarInt(),b.readInt(),new BigInteger(b.readUtf(32)));
    }

    static void study(int menu,UUID session,int sequence,LaptopMenu.StudyQuote quote,boolean withStack){
        NET.sendToServer(new Study(menu,session,sequence,quote,withStack));
    }

    static void promptStudy(ServerPlayer player,int menu,UUID session,LaptopMenu.StudyQuote quote){
        NET.send(player,new StudyPrompt(menu,session,quote));
    }

    static void depositGeneration(ServerPlayer player,int menu,UUID session,int generation){
        NET.send(player,new DepositGeneration(menu,session,generation));
    }

    static void researchMask(ServerPlayer player,int menu,UUID session,int start,int count,long mask){
        NET.send(player,new ResearchMask(menu,session,start,count,mask));
    }

    static void refreshResearch(ServerPlayer player){
        if(player.connection==null||!player.connection.isAcceptingMessages())return;
        invalidatePriceSnapshot(player);
        NET.send(player,new PriceInvalidated());
        if(player.containerMenu instanceof LaptopMenu menu)menu.syncResearchMask(player);
    }

    static void studied(ServerPlayer player,int menu,UUID session,int offer){
        NET.send(player,new Studied(menu,session,offer));
    }

    static void deposit(int menu,UUID session,int sequence,int offer,int observed,int quantity,int generation){
        NET.sendToServer(new Deposit(menu,session,sequence,offer,observed,quantity,generation));
    }

    static void setAutoDeposit(int menu,UUID session,int sequence,boolean enabled){
        NET.sendToServer(new AutoToggle(menu,session,sequence,enabled));
    }

    static void syncAutoDeposit(ServerPlayer player,int menu,UUID session,boolean enabled){
        NET.send(player,new AutoState(menu,session,enabled));
    }

    static void creditedSale(ServerPlayer player,int menu,UUID session,UUID receipt,BigInteger cents){
        NET.send(player,new CreditedSale(menu,session,receipt,cents));
    }

    static void marketTrade(ServerPlayer player,int menu,BlockPos position,BigInteger cents){
        NET.send(player,new MarketTrade(menu,position,cents));
    }

    static void realtyCompleted(ServerPlayer player,UUID request,String name,long cents){
        NET.send(player,new RealtyCompleted(request,name,cents));
    }

    // Only the PLAY_TO_CLIENT callbacks load this client-only class.
    private static final class Receive {
        static void realtyCompleted(RealtyCompleted message){
            com.sss.cryptoeconomy.realty.RealtyPurchaseBanner.show(Minecraft.getInstance(),
                    message.request(),message.name(),message.cents());
        }

        static void invalidatePrices(){LaptopPriceTooltips.invalidatePriceSnapshot();}

        private static LaptopMenu current(int id){
            var player=Minecraft.getInstance().player;
            return player!=null&&player.containerMenu instanceof LaptopMenu menu&&menu.containerId==id?menu:null;
        }

        static void history(HistoryResponse message){
            var menu=current(message.menu());
            if(menu!=null)menu.acceptShopHistory(message.session(),message.generation(),message.result());
        }

        static void bought(QuickPurchaseReceipt message){
            var menu=current(message.menu());
            if(menu!=null)menu.acceptQuickPurchaseReceipt(message.session(),message.offer(),message.quantity());
        }

        static void offers(Offers message){
            if(message.menu()==PRICE_SNAPSHOT){
                LaptopPriceTooltips.acceptPrices(message.session(),message.start(),message.entries(),message.learnedMask());
                return;
            }
            var menu=current(message.menu());
            if(menu!=null)menu.acceptOffers(message.session(),message.start(),message.entries(),message.learnedMask());
        }

        static void balance(Balance message){
            var menu=current(message.menu());
            if(menu!=null)menu.acceptBalance(message.session(),message.value());
        }

        static void researchMask(ResearchMask message){
            var menu=current(message.menu());
            if(menu!=null)menu.acceptResearchMask(message.session(),message.start(),message.count(),message.mask());
        }

        static void studied(Studied message){
            var menu=current(message.menu());
            if(menu!=null)menu.acceptStudied(message.session(),message.offer());
        }

        static void auto(AutoState message){
            var menu=current(message.menu());
            if(menu!=null)menu.syncAutoDeposit(message.session(),message.enabled());
        }

        static void generation(DepositGeneration message){
            var menu=current(message.menu());
            if(menu!=null)menu.acceptDepositGeneration(message.session(),message.generation());
        }

        static void prompt(StudyPrompt message){
            var menu=current(message.menu());
            if(menu!=null)menu.acceptAutoStudyPrompt(message.session(),message.quote());
        }

        static void marketTrade(MarketTrade message){
            var player=Minecraft.getInstance().player;
            if(player!=null&&player.containerMenu instanceof MarketInterfaceMenu menu&&menu.containerId==message.menu())
                menu.acceptTradeNotice(message.position(),message.cents());
        }
        static void sale(CreditedSale message){
            var menu=current(message.menu());
            if(menu!=null)menu.acceptCreditedSale(message.session(),message.receipt(),message.cents());
        }
    }
}

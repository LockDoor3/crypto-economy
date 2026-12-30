package com.sss.cryptoexchange.network;

import com.google.gson.Gson;
import com.sss.cryptoexchange.CryptoExchange;
import com.sss.cryptoexchange.client.ClientExchangePackets;
import com.sss.cryptoexchange.economy.ExchangeQueries;
import com.sss.cryptoexchange.economy.MarketAsset;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.math.BigDecimal;
import java.util.List;

public final class ExchangeWire {
    private static final String VERSION = "12";
    private static final int MAX_INTERVAL_LENGTH = 16;
    private static final int MAX_PAYLOAD = 768_000;
    private static final Gson JSON = new Gson();
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(CryptoExchange.LEGACY_ID, "exchange"), () -> VERSION, VERSION::equals, VERSION::equals);

    public enum Query { QUOTES, ACCOUNT, CANDLES, HISTORY, MINING_STATS, SHOP_STATS }
    public record Request(int menu, Query query, MarketAsset asset, String interval, long offset, boolean futures) {}
    public record Action(int menu, String command, boolean accountBound, java.util.UUID fundingTeam) {
        public Action(int menu,String command){this(menu,command,false,null);}
        public Action { if(!accountBound&&fundingTeam!=null)throw new IllegalArgumentException("Unbound action has a funding account"); }
    }
    public record Notice(int menu, Component text) {}
    public record Activity(MarketAsset asset, String type, Component text) {}
    /** Informational last observed price; Quote.lastSpot refers to the request's selected market. */
    public record LastSpotDisplay(BigDecimal price, Long ageMillis) {}
    public record Quote(MarketAsset asset, BigDecimal price, BigDecimal mark, BigDecimal change, BigDecimal high,
                        BigDecimal low, BigDecimal volume, BigDecimal supply, BigDecimal cap, String status, long ageMillis,
                        LastSpotDisplay lastSpot) {
        public Quote(MarketAsset asset, BigDecimal price, BigDecimal mark, BigDecimal change, BigDecimal high,
                     BigDecimal low, BigDecimal volume, BigDecimal supply, BigDecimal cap, String status) {
            this(asset, price, mark, change, high, low, volume, supply, cap, status, 0, null);
        }
    }
    public record Holding(MarketAsset asset, BigDecimal total, BigDecimal free, BigDecimal worldTotal, BigDecimal availableSupply) {}
    public record Position(String id, MarketAsset asset, String side, int leverage, BigDecimal margin,
                           BigDecimal size, BigDecimal entry, BigDecimal liquidation, BigDecimal stop, BigDecimal take,
                           BigDecimal unrealized, BigDecimal quantity) {}
    public record Order(String id, MarketAsset asset, String kind, String side, BigDecimal amount, BigDecimal trigger) {}
    public record Stats(long trades, long wins, long exits, long liquidations, BigDecimal turnover, BigDecimal realized,
                        BigDecimal unrealized, BigDecimal deposits, BigDecimal withdrawals,
                        BigDecimal fees, boolean legacyFees, long losses) {
        public Stats(long trades, long wins, long exits, long liquidations, BigDecimal turnover, BigDecimal realized,
                     BigDecimal unrealized, BigDecimal deposits, BigDecimal withdrawals, BigDecimal fees, boolean legacyFees) {
            this(trades, wins, exits, liquidations, turnover, realized, unrealized, deposits, withdrawals, fees, legacyFees, 0);
        }
    }
    public record Rates(BigDecimal emcPerUsdt, BigDecimal withdrawalFee, BigDecimal minimum) {}
    public record Allocation(String name, BigDecimal value) {}
    public record PortfolioValues(BigDecimal spot, BigDecimal futures, BigDecimal reserved) {}
    public record ValuePoint(long time, BigDecimal value) {}
    public record TradeMarker(long time, BigDecimal price, boolean buy) {}
    public record Health(String spot, String futures, String supply, boolean spotFresh, boolean futuresFresh) {
        public Health(String spot, String futures, String supply) { this(spot, futures, supply, false, false); }
    }
    public record FuturesCapacity(BigDecimal margin, boolean positionSpace, int orderSlots) {}
    public record Account(String emc, BigDecimal free, BigDecimal total, BigDecimal pending, BigDecimal equity,
                          boolean partial, List<Holding> holdings, List<Position> positions, List<Order> spotOrders,
                          List<Order> futuresOrders, Stats stats, List<ValuePoint> series,
                          MarketAsset markerAsset, List<TradeMarker> markers, Rates rates, List<Allocation> allocation, PortfolioValues portfolio,
                          FuturesCapacity futuresCapacity, java.util.UUID fundingTeam) {
        public boolean sharedBalance(){return fundingTeam!=null;}
        public Account(String emc, BigDecimal free, BigDecimal total, BigDecimal pending, BigDecimal equity,
                       boolean partial, List<Holding> holdings, List<Position> positions, List<Order> spotOrders,
                       List<Order> futuresOrders, Stats stats, List<ValuePoint> series, MarketAsset markerAsset,
                       List<TradeMarker> markers, Rates rates, List<Allocation> allocation, PortfolioValues portfolio,
                       FuturesCapacity futuresCapacity) {
            this(emc,free,total,pending,equity,partial,holdings,positions,spotOrders,futuresOrders,stats,series,
                    markerAsset,markers,rates,allocation,portfolio,futuresCapacity,null);
        }
        public Account(String emc, BigDecimal free, BigDecimal total, BigDecimal pending, BigDecimal equity,
                       boolean partial, List<Holding> holdings, List<Position> positions, List<Order> spotOrders,
                       List<Order> futuresOrders, Stats stats, List<ValuePoint> series, MarketAsset markerAsset,
                       List<TradeMarker> markers) {
            this(emc, free, total, pending, equity, partial, holdings, positions, spotOrders, futuresOrders,
                    stats, series, markerAsset, markers, null, List.of(), null, null);
        }
    }
    public record Candle(long opened, BigDecimal open, BigDecimal high, BigDecimal low, BigDecimal close, BigDecimal volume) {}
    public record SoldItem(String id,int quantity) {}
    public record HistoryReason(String kind, String previousSpeed, String nextSpeed) {}
    public record History(long time, String operation, BigDecimal amount, BigDecimal profit, boolean alternate,
                          String currency, String counterparty, BigDecimal usdtValue, MarketAsset tradeAsset, BigDecimal tradeQuantity,
                          SoldItem soldItem, String buildingName, HistoryReason reason) {
        public History(long time, String operation, BigDecimal amount, BigDecimal profit, boolean alternate,
                       String currency, String counterparty, BigDecimal usdtValue, MarketAsset tradeAsset, BigDecimal tradeQuantity,
                       SoldItem soldItem, String buildingName) {
            this(time, operation, amount, profit, alternate, currency, counterparty, usdtValue, tradeAsset, tradeQuantity,
                    soldItem, buildingName, null);
        }
        public History(long time, String operation, BigDecimal amount, BigDecimal profit, boolean alternate,
                       String currency, String counterparty, BigDecimal usdtValue, MarketAsset tradeAsset, BigDecimal tradeQuantity) {
            this(time, operation, amount, profit, alternate, currency, counterparty, usdtValue, tradeAsset, tradeQuantity, null, null);
        }
    }
    public record ShopTotals(BigDecimal received,BigDecimal spent,BigDecimal realtySpent) {}
    public record Reply(int menu, Query query, MarketAsset asset, String interval, long offset, boolean futures,
                        List<Quote> quotes, Account account, List<Candle> candles, List<History> history, Health health,
                        String candleState, com.sss.mining.MiningStatistics.Summary miningStats, List<ShopTotals> shopStats) {
        public Reply(int menu, Query query, MarketAsset asset, String interval, long offset, boolean futures,
                     List<Quote> quotes, Account account, List<Candle> candles, List<History> history, Health health,
                     String candleState, com.sss.mining.MiningStatistics.Summary miningStats) {
            this(menu,query,asset,interval,offset,futures,quotes,account,candles,history,health,candleState,miningStats,null);
        }
        public Reply(int menu, Query query, MarketAsset asset, String interval, long offset, boolean futures,
                     List<Quote> quotes, Account account, List<Candle> candles, List<History> history, Health health,
                     String candleState) {
            this(menu, query, asset, interval, offset, futures, quotes, account, candles, history, health, candleState, null);
        }
        public Reply(int menu, Query query, MarketAsset asset, String interval, long offset, boolean futures,
                     List<Quote> quotes, Account account, List<Candle> candles, List<History> history, Health health) {
            this(menu, query, asset, interval, offset, futures, quotes, account, candles, history, health, null);
        }
    }

    private ExchangeWire() {}

    public static void register() {
        CHANNEL.messageBuilder(Request.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(ExchangeWire::encodeRequest).decoder(ExchangeWire::decodeRequest)
                .consumerMainThread((message, context) -> {
                    var sender = context.get().getSender();
                    if (sender != null) {
                        ExchangeQueries.handle(sender, message);
                    }
                }).add();
        CHANNEL.messageBuilder(Reply.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((message, buffer) -> buffer.writeUtf(JSON.toJson(message), MAX_PAYLOAD))
                .decoder(buffer -> JSON.fromJson(buffer.readUtf(MAX_PAYLOAD), Reply.class))
                .consumerMainThread((message, context) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientExchangePackets.receive(message))).add();
        CHANNEL.messageBuilder(Action.class, 2, NetworkDirection.PLAY_TO_SERVER)
                .encoder((message, buffer) -> {
                    buffer.writeVarInt(message.menu());buffer.writeUtf(message.command(),240);
                    buffer.writeBoolean(message.accountBound());buffer.writeBoolean(message.fundingTeam()!=null);
                    if(message.fundingTeam()!=null)buffer.writeUUID(message.fundingTeam());
                })
                .decoder(buffer -> new Action(buffer.readVarInt(),buffer.readUtf(240),buffer.readBoolean(),buffer.readBoolean()?buffer.readUUID():null))
                .consumerMainThread((message, context) -> {
                    var sender = context.get().getSender();
                    if (sender != null) ExchangeQueries.action(sender, message);
                }).add();
        CHANNEL.messageBuilder(Notice.class, 3, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((message, buffer) -> { buffer.writeVarInt(message.menu()); buffer.writeComponent(message.text()); })
                .decoder(buffer -> new Notice(buffer.readVarInt(), buffer.readComponent()))
                .consumerMainThread((message, context) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientExchangePackets.show(message))).add();
        CHANNEL.messageBuilder(Activity.class, 4, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((message, buffer) -> {
                    buffer.writeBoolean(message.asset() != null);
                    if (message.asset() != null) buffer.writeEnum(message.asset());
                    buffer.writeUtf(message.type(), 32);
                    buffer.writeComponent(message.text());
                })
                .decoder(buffer -> new Activity(buffer.readBoolean() ? buffer.readEnum(MarketAsset.class) : null,
                        buffer.readUtf(32), buffer.readComponent()))
                .consumerMainThread((message, context) ->
                        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientExchangePackets.activity(message))).add();
    }

    public static void request(Request request) {
        CHANNEL.sendToServer(request);
    }

    public static void send(ServerPlayer player, Reply reply) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), reply);
    }

    public static void action(Action action) {
        CHANNEL.sendToServer(action);
    }

    public static void notice(ServerPlayer player, Notice notice) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), notice);
    }

    public static void activity(ServerPlayer player, Activity activity) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), activity);
    }

    private static void encodeRequest(Request request, FriendlyByteBuf buffer) {
        buffer.writeVarInt(request.menu());
        buffer.writeEnum(request.query());
        buffer.writeEnum(request.asset());
        buffer.writeUtf(request.interval(), MAX_INTERVAL_LENGTH);
        buffer.writeLong(request.offset());
        buffer.writeBoolean(request.futures());
    }

    private static Request decodeRequest(FriendlyByteBuf buffer) {
        return new Request(buffer.readVarInt(), buffer.readEnum(Query.class), buffer.readEnum(MarketAsset.class),
                buffer.readUtf(MAX_INTERVAL_LENGTH), buffer.readLong(), buffer.readBoolean());
    }
}

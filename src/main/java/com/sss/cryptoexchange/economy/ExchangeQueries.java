package com.sss.cryptoexchange.economy;

import static com.sss.cryptoeconomy.DiagnosticProbe.reject;

import com.sss.cryptoeconomy.CryptoEconomyCommands;
import com.sss.cryptoexchange.network.ExchangeWire;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.commands.CommandSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.TimeUnit;

import static com.sss.cryptoexchange.network.ExchangeWire.*;

public final class ExchangeQueries {
    private static final Map<ServerPlayer, EnumMap<Query, Long>> REQUESTS = new WeakHashMap<>();
    public static final int ACTION_COOLDOWN_MS = 350, QUERY_COOLDOWN_MS = 750;
    public static final String ACTION_BUSY_KEY = "gui.crypto_exchange.action_cooldown";
    private record ActionWindow(long started, boolean notified) {}
    private static final Map<ServerPlayer, ActionWindow> ACTIONS = new WeakHashMap<>();
    private static final java.util.regex.Pattern PLAYER_ACTION = java.util.regex.Pattern.compile(
            "(?:spot|order|transfer|transfer_asset|transfer_confirm|futures) [A-Za-z0-9_. -]{1,220}");

    private ExchangeQueries() {}

    public static void action(ServerPlayer player, Action action) {
        if (!active(player, action.menu())) {reject("exchange","action","stale_menu");return;}
        if (!PLAYER_ACTION.matcher(action.command()).matches()) {reject("exchange","action","invalid_command");return;}
        var server=player.level().getServer();
        if(!com.sss.cryptoeconomy.teams.TeamData.effectiveAvailable(server))return;
        var activeTeam=TeamWallet.activeShopTeam(server,player.getUUID());
        if((!action.accountBound()&&activeTeam!=null)||!java.util.Objects.equals(activeTeam,action.fundingTeam())){
            reject("exchange","action","funding_account_changed");
            notice(player,new Notice(action.menu(),Component.translatableWithFallback("gui.crypto_economy.teams.balance_changed","Shared balance changed; try again")));
            return;
        }
        long now = System.nanoTime();
        ActionWindow last = ACTIONS.get(player);
        if (last != null && now - last.started() < TimeUnit.MILLISECONDS.toNanos(ACTION_COOLDOWN_MS)) {
            if (!last.notified()) {
                reject("exchange","action","rate_limit");
                ACTIONS.put(player, new ActionWindow(last.started(), true));
                notice(player, new Notice(action.menu(), Component.translatable(ACTION_BUSY_KEY)));
            }
            return;
        }
        ACTIONS.put(player, new ActionWindow(now, false));
        var menu = player.containerMenu;
        var source = player.createCommandSourceStack().withSource(new CommandSource() {
            @Override public void sendSystemMessage(Component message) {
                if (player.containerMenu == menu && active(player, action.menu())) {
                    notice(player, new Notice(action.menu(), message));
                }
            }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        });
        player.level().getServer().getCommands().performPrefixedCommand(source, CryptoEconomyCommands.CRYPTO_PATH + action.command());
    }

    public static void handle(ServerPlayer player, Request request) {
        if (!active(player, request) || request.offset() < 0 || (request.query() == Query.HISTORY && request.offset() > 1000)) {
            return;
        }
        var world = EconomyLifecycle.get(player.level().getServer());
        if (world == null) {
            return;
        }
        var recent = REQUESTS.computeIfAbsent(player, unused -> new EnumMap<>(Query.class));
        long now = System.nanoTime();
        Long previous = recent.get(request.query());
        if (previous != null && now - previous < TimeUnit.MILLISECONDS.toNanos(QUERY_COOLDOWN_MS)) {
            return;
        }
        recent.put(request.query(), now);
        var menu = player.containerMenu;
        switch (request.query()) {
            case SHOP_STATS -> world.submit(ledger -> ledger.shopTotals(player.getUUID()).stream()
                    .map(totals -> new ShopTotals(totals.received(),totals.spent(),totals.realtySpent())).toList())
                    .whenComplete((totals,error) -> player.level().getServer().execute(() -> respond(player,menu,
                        new Reply(request.menu(),request.query(),request.asset(),request.interval(),request.offset(),request.futures(),
                                null,null,null,null,null,null,null,totals))));
            case MINING_STATS -> respond(player, menu, new Reply(request.menu(), request.query(),
                    request.asset(), request.interval(), request.offset(), request.futures(),
                    null, null, null, null, null, null, com.sss.mining.MiningStatistics.forPlayer(player)));
            case QUOTES -> {
                Instant stamp = Instant.now();
                boolean live = !world.markets.fixedPriceMode();
                send(player, new Reply(request.menu(), request.query(), request.asset(), request.interval(),
                        request.offset(), request.futures(), quotes(world, request.futures()), null, null, null, new Health(
                        world.markets.spotHealth().name(),
                        live ? world.markets.futuresHealth().name() : "OFFLINE",
                        live ? world.markets.supplyHealth().name() : "OFFLINE",
                        world.markets.hasFreshQuotes(false, stamp), live && world.markets.hasFreshQuotes(true, stamp))));
            }
            case ACCOUNT -> {
                var uuid = player.getUUID();
                if(!com.sss.cryptoeconomy.teams.TeamData.effectiveAvailable(player.level().getServer()))return;
                var fundingTeam=TeamWallet.activeShopTeam(player.level().getServer(),uuid);
                world.submit(ledger -> account(world, ledger, uuid,fundingTeam, (int) Math.min(request.offset(), PortfolioSnapshots.WALLET_HOUR), request.asset(),
                        request.futures())).whenComplete((account, error) ->
                        player.level().getServer().execute(() -> {
                            if(!com.sss.cryptoeconomy.teams.TeamData.effectiveAvailable(player.level().getServer()))return;
                            if(java.util.Objects.equals(fundingTeam,TeamWallet.activeShopTeam(player.level().getServer(),uuid)))
                                respond(player, menu, reply(request, null, account, null, null));
                        }));
            }
            case CANDLES -> world.markets.candles(request.asset(), request.interval(), request.offset(), request.futures())
                    .whenComplete((data, error) -> {
                        var candles = error != null ? List.<Candle>of() : data.stream().map(candle ->
                                new Candle(candle.opened(), candle.open(), candle.high(), candle.low(),
                                        candle.close(), candle.volume())).toList();
                        player.level().getServer().execute(() -> respond(player, menu, new Reply(request.menu(), request.query(), request.asset(), request.interval(),
                                request.offset(), request.futures(), null, null, candles, null, null,
                                world.markets.candleState(error, request.futures()))));
                    });
            case HISTORY -> {
                var uuid = player.getUUID();
                boolean snapshot = java.util.Set.of("ALL", "TRN", "SPT", "FUT", "EMC", "MIN", "SHOP", "REALTY").contains(request.interval());
                int count = snapshot ? UsdtLedger.HISTORY_LIMIT : 25;
                Map<java.util.UUID,SoldItem> soldItems = request.interval().equals("SHOP") || request.interval().equals("ALL_UI")
                        ? com.sss.cryptoeconomy.ShopSaleHistory.snapshot(player) : Map.of();
                boolean display = java.util.Set.of("ALL_UI","TRN","SPT","FUT","MIN","SHOP","REALTY").contains(request.interval());
                var buildings = request.interval().equals("REALTY") || request.interval().equals("ALL_UI")
                        || request.interval().equals("ALL") || !snapshot
                        ? com.sss.cryptoeconomy.realty.RealtyBuild.historyBuildings(player)
                        : Map.<java.util.UUID,RealtyWallet.HistoryBuilding>of();
                world.submit(ledger -> (display
                        ? ledger.displayHistory(uuid, request.interval(), (int) request.offset())
                        : ledger.historyRows(uuid, (int) request.offset(), count, entry -> historyCategory(request.interval(), entry.operation())))
                        .stream().map(row -> historyEntry(uuid, row, soldItems, buildings)).toList())
                        .whenComplete((history, error) -> player.level().getServer().execute(() -> respond(player, menu,
                                reply(request, null, null, null, history))));
            }
        }
    }

    private static History historyEntry(java.util.UUID viewer, UsdtLedger.HistoryRow row,
                                        Map<java.util.UUID,SoldItem> soldItems,
                                        Map<java.util.UUID,RealtyWallet.HistoryBuilding> buildings) {
        var entry = row.entry();
        BigDecimal amount = entry.amount();
        BigDecimal usdtValue = row.turnover();
        UsdtLedger.SpotAmount trade = null;
        String currency = "USDT", counterparty = null;
        switch (entry.operation()) {
            case TRANSFER, SPOT_TRANSFER -> {
                var transfer = TransferRecord.read(entry);
                boolean outgoing = viewer.equals(entry.player());
                amount = outgoing ? amount.negate() : transfer.net(amount);
                counterparty = outgoing ? transfer.recipientName() : transfer.senderName();
                if (transfer.asset() != null) {
                    currency = transfer.asset().name();
                    if (transfer.price() != null) usdtValue = amount.abs().multiply(transfer.price());
                }
            }
            case MINING_CREDIT -> currency = MiningReceiptValue.parse(entry.details()).asset().name();
            case SPOT_BUY, SPOT_SELL -> {
                if (entry.details() != null) trade = UsdtLedger.spotAmount(entry);
                if (entry.operation() == UsdtLedger.Operation.SPOT_BUY) amount = amount.negate();
            }
            case SELL_USDT, SHOP_PURCHASE, REALTY_PURCHASE, TAKE, FUT_OPEN, FUT_INCREASE, FUT_MARGIN -> amount = amount.negate();
            case SPOT_ORDER -> currency = SpotOrder.fromJournal(entry).asset().name();
            case SPOT_CANCEL -> currency = null;
            default -> { }
        }
        SoldItem soldItem = null;
        if (entry.operation() == UsdtLedger.Operation.SHOP_PURCHASE || entry.operation() == UsdtLedger.Operation.SHOP_SALE) {
            soldItem = soldItems.get(entry.id());
            if (soldItem == null && entry.details() != null) {
                try { soldItem = soldItems.get(java.util.UUID.fromString(entry.details())); }
                catch (IllegalArgumentException ignored) { }
            }
        }
        var realty = RealtyWallet.historyBuilding(viewer, entry, buildings);
        return new History(entry.time().toEpochMilli(), entry.operation().name(), amount, row.profit(),
                row.alternate(), currency, counterparty, usdtValue,
                trade == null ? row.asset() : trade.asset(), trade == null ? row.signedQuantity() : trade.tokens(),
                soldItem, realty == null ? null : realty.name(), realty == null || realty.reason() == null ? null
                        : new com.sss.cryptoexchange.network.ExchangeWire.HistoryReason(realty.reason(), realty.previousSpeed(), realty.nextSpeed()));
    }

    private static boolean historyCategory(String category, UsdtLedger.Operation operation) {
        return switch (category) {
            case "TRN" -> operation == UsdtLedger.Operation.TRANSFER || operation == UsdtLedger.Operation.SPOT_TRANSFER;
            case "SPT" -> operation.name().startsWith("SPOT_");
            case "FUT" -> operation.name().startsWith("FUT_");
            case "EMC" -> operation == UsdtLedger.Operation.BUY_USDT || operation == UsdtLedger.Operation.SELL_USDT;
            case "SHOP" -> operation == UsdtLedger.Operation.SHOP_PURCHASE || operation == UsdtLedger.Operation.SHOP_SALE;
            case "REALTY" -> operation == UsdtLedger.Operation.REALTY_PURCHASE || operation == UsdtLedger.Operation.REALTY_REFUND;
            case "MIN" -> operation == UsdtLedger.Operation.MINING_CREDIT;
            default -> true;
        };
    }

    private static Reply reply(Request request, List<Quote> quotes, Account account, List<Candle> candles,
                               List<History> history) {
        return new Reply(request.menu(), request.query(), request.asset(), request.interval(), request.offset(),
                request.futures(), quotes, account, candles, history, null);
    }

    private static void respond(ServerPlayer player, AbstractContainerMenu menu, Reply reply) {
        if (player.containerMenu == menu && active(player, reply.menu())) {
            send(player, reply);
        }
    }

    private static boolean active(ServerPlayer player, Request request) {
        return active(player, request.menu());
    }

    private static boolean active(ServerPlayer player, int menuId) {
        return player.level().getServer().getPlayerList().getPlayer(player.getUUID()) == player
                && player.containerMenu instanceof ExchangeMenu menu
                && menu.containerId == menuId && menu.stillValid(player);
    }

    private static List<Quote> quotes(WorldEconomy world, boolean futures) {
        Instant now = Instant.now();
        var result = new ArrayList<Quote>();
        for (MarketAsset asset : MarketAsset.values()) {
            var spot = world.markets.quote(asset, now);
            var daily = futures ? world.markets.futuresStats(asset) : spot;
            if (daily != null && daily.time().isBefore(now.minusSeconds(90))) daily = null;
            var future = futures ? world.markets.futuresQuote(asset, now) : null;
            // The existing optional lastSpot field is an informational last price for this request's market.
            var lastSpot = futures ? (future == null ? world.markets.lastFuturesDisplay(asset, now) : null)
                    : (spot == null ? world.markets.lastSpotDisplay(asset, now) : null);
            var supply = world.markets.supply(asset);
            result.add(new Quote(asset, futures ? future == null ? null : future.price() : spot == null ? null : spot.price(),
                    futures ? world.markets.futuresMark(asset, now) : null, daily == null ? null : daily.changePercent(),
                    daily == null ? null : daily.high(), daily == null ? null : daily.low(), daily == null ? null : daily.volume(),
                    supply == null ? null : supply.circulating(), supply == null ? null : supply.marketCap(),
                    world.markets.status(asset, now, futures).name(),
                    futures && future != null ? Math.max(0, java.time.Duration.between(future.time(), now).toMillis())
                            : spot == null ? 0 : Math.max(0, java.time.Duration.between(spot.time(), now).toMillis()),
                    lastSpot == null ? null : new LastSpotDisplay(lastSpot.price(), lastSpot.ageMillis())));
        }
        return result;
    }

    private static Account account(WorldEconomy world, UsdtLedger ledger, java.util.UUID uuid,java.util.UUID fundingTeam,
                                   int period, MarketAsset asset, boolean futuresMode) {
        // This runs on the serial ledger worker. Reuse this request's order snapshot
        // both for reserved token counts and the rows sent to the client.
        var orders = ledger.spotOrders(uuid);
        var sellReservations = SpotOrder.saleReservations(orders);
        var holdings = new ArrayList<Holding>();
        for (MarketAsset held : MarketAsset.values()) {
            var supply = world.markets.supply(held);
            BigDecimal total = ledger.spotBalance(uuid, held);
            holdings.add(new Holding(held, total, total.subtract(sellReservations.getOrDefault(held,BigDecimal.ZERO)),
                    ledger.serverSpotHoldings(held), ledger.availableSpotSupply(held, supply == null ? null : supply.circulating())));
        }
        Instant now = Instant.now();
        var positions = ledger.futuresPositions(uuid).stream().map(position -> {
            var mark = world.markets.futuresMark(position.asset(), now);
            return new Position(position.id().toString(), position.asset(), position.side().name(), position.leverage(),
                    position.margin(), position.notional(), position.entryPrice(), position.liquidationPrice(),
                    position.protection().stop(), position.protection().take(), mark == null ? null
                            : position.settlementPnl(mark), position.quantity());
        }).toList();
        var spot = orders.stream().map(order -> new Order(order.id().toString(), order.asset(),
                order.kind().name(), order.buy() ? "BUY" : "SELL", order.quantity(), order.trigger())).toList();
        var futures = ledger.futuresLimits(uuid).stream().map(order -> new Order(order.id().toString(), order.asset(),
                "LIMIT", order.side().name(), order.margin(), order.price())).toList();
        var balance = ledger.fundedBalance(uuid,fundingTeam);
        BigDecimal equity = balance.available();
        BigDecimal free = ledger.freeUsdt(uuid,fundingTeam);
        BigDecimal reserved = balance.available().subtract(free);
        var allocation = new ArrayList<Allocation>();
        allocation.add(new Allocation("USDT", free));
        BigDecimal unrealized = BigDecimal.ZERO;
        boolean partial = false, spotPartial = false, futuresPartial = false;
        BigDecimal spotValue = BigDecimal.ZERO;
        for (Holding holding : holdings) {
            if (holding.total().signum() == 0) continue;
            var quote = world.markets.quote(holding.asset(), now);
            if (quote == null) partial = spotPartial = true;
            else {
                BigDecimal value = holding.total().multiply(quote.price());
                spotValue = spotValue.add(value);
                equity = equity.add(value);
                reserved = reserved.add(holding.total().subtract(holding.free()).multiply(quote.price()));
                allocation.add(new Allocation(holding.asset().name(), holding.free().multiply(quote.price())));
                unrealized = unrealized.add(value.subtract(ledger.spotCostBasis(uuid, holding.asset())));
            }
        }
        BigDecimal futuresValue = BigDecimal.ZERO;
        for (Position position : positions) {
            if (position.unrealized() == null) partial = futuresPartial = true;
            else {
                BigDecimal value = position.margin().add(position.unrealized()).max(BigDecimal.ZERO);
                equity = equity.add(value);
                futuresValue = futuresValue.add(value);
                unrealized = unrealized.add(position.unrealized());
            }
        }
        allocation.add(new Allocation("futures", futuresValue));
        allocation.add(new Allocation("reserved", reserved));
        var stats = ledger.stats(uuid);
        Stats view = new Stats(stats.trades(), stats.wins(), stats.exits(), stats.liquidations(), stats.turnover(),
                stats.realized(), partial ? null : unrealized, stats.deposits(), stats.withdrawals(), stats.fees(), stats.legacyFees(), stats.losses());
        var series = world.portfolio.update(uuid, now.toEpochMilli(), equity.subtract(balance.available()).add(ledger.balance(uuid).available()), !partial, period);
        var markers = futuresMode ? List.<TradeMarker>of() : ledger.history(uuid, 0, 75, entry ->
                (entry.operation() == UsdtLedger.Operation.SPOT_BUY || entry.operation() == UsdtLedger.Operation.SPOT_SELL)
                        && entry.details().startsWith(asset.name() + ":")).stream().map(entry -> {
                    BigDecimal quantity = new BigDecimal(entry.details().split(":", -1)[1]);
                    return new TradeMarker(entry.time().toEpochMilli(), entry.amount().divide(quantity, 16,
                            java.math.RoundingMode.HALF_EVEN), entry.operation() == UsdtLedger.Operation.SPOT_BUY);
                }).toList();
        return new Account(null, free, balance.available(), balance.pending(), partial ? null : equity, partial,
                holdings, positions, spot, futures, view, series, asset, markers,
                null, List.copyOf(allocation),
                new PortfolioValues(spotPartial ? null : spotValue, futuresPartial ? null : futuresValue, spotPartial ? null : reserved),
                new FuturesCapacity(free.min(ExchangeRates.MAX_FUTURES_MARGIN_USDT), ledger.hasFuturePositionSpace(uuid), ledger.freeOrderSlots(uuid)),fundingTeam);
    }
}

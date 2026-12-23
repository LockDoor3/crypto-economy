package com.sss.cryptoexchange.economy;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.UUID;

import static com.sss.cryptoexchange.economy.MarketAsset.BTC;
import static com.sss.cryptoexchange.economy.SpotOrder.Kind.*;
import static com.sss.cryptoexchange.economy.UsdtLedger.Operation.SET;
import static com.sss.cryptoexchange.economy.UsdtLedger.Operation.TAKE;

public final class SpotTradingTest {
    public static void main(String[] args) throws IOException {
        var file = Files.createTempDirectory("projecte-crypto-spot-").resolve("ledger.journal");
        UUID player = UUID.randomUUID();
        try (var ledger = new UsdtLedger(file)) {
            ledger.apply(UUID.randomUUID(), SET, player, null, d("100"));
            reject(() -> ledger.spotTrade(UUID.randomUUID(), player, BTC, true, d("2"), d("10"), null));
            reject(() -> ledger.spotTrade(UUID.randomUUID(), player, BTC, true, d("2"), d("10"), d("1")));
            reject(() -> ledger.spotTrade(UUID.randomUUID(), player, BTC, true, d("0.4"), d("10"), d("99")));
            ledger.spotTrade(UUID.randomUUID(), player, BTC, true, d("2"), d("10"), d("99"));
            amount("2", ledger.spotBalance(player, BTC));
            amount("80", ledger.freeUsdt(player));

            var limit = new SpotOrder(UUID.randomUUID(), player, BTC, LIMIT, true, d("2"), d("10"), d("12"));
            ledger.saveSpotOrder(limit);
            amount("60", ledger.freeUsdt(player));
            reject(() -> ledger.apply(UUID.randomUUID(), TAKE, player, null, d("61")));
            ledger.processSpotOrders(BTC, d("11"), d("99"));
            require(ledger.spotOrders(player).size() == 1);
        }
        try (var restarted = new UsdtLedger(file)) {
            require(restarted.spotOrders(player).size() == 1);
            amount("60", restarted.freeUsdt(player));
            restarted.processSpotOrders(BTC, d("9"), d("3"));
            require(restarted.spotOrders(player).size() == 1);
            restarted.processSpotOrders(BTC, d("9"), d("99"));
            restarted.processSpotOrders(BTC, d("9"), d("99"));
            require(restarted.spotOrders(player).isEmpty());
            amount("4", restarted.spotBalance(player, BTC));
            amount("62", restarted.freeUsdt(player));

            var sell = new SpotOrder(UUID.randomUUID(), player, BTC, TAKE_PROFIT, false, d("3"), d("11"), d("9"));
            restarted.saveSpotOrder(sell);
            amount("1", restarted.freeTokens(player, BTC));
            reject(() -> restarted.spotTrade(UUID.randomUUID(), player, BTC, false, d("2"), d("10"), null));
            restarted.cancelSpotOrder(player, sell.id());
            amount("4", restarted.freeTokens(player, BTC));
            var trail = new SpotOrder(UUID.randomUUID(), player, BTC, TRAILING_PERCENT, false,
                    d("2"), d("10"), d("10"));
            restarted.saveSpotOrder(trail);
            restarted.processSpotOrders(BTC, d("20"), null);
        }
        try (var recovered = new UsdtLedger(file)) {
            amount("20", recovered.spotOrders(player).get(0).peak());
            recovered.processSpotOrders(BTC, d("18.01"), null);
            require(recovered.spotOrders(player).size() == 1);
            recovered.processSpotOrders(BTC, d("18"), null);
            amount("2", recovered.spotBalance(player, BTC));
            amount("98", recovered.freeUsdt(player));
            require(recovered.spotOrders(player).isEmpty());
            var stop = new SpotOrder(UUID.randomUUID(), player, BTC, STOP_LOSS, false, d("1"), d("12"), d("18"));
            recovered.saveSpotOrder(stop);
            recovered.processSpotOrders(BTC, d("12.01"), null);
            require(recovered.spotOrders(player).size() == 1);
            recovered.processSpotOrders(BTC, d("12"), null);
            amount("110", recovered.freeUsdt(player));
            var absolute = new SpotOrder(UUID.randomUUID(), player, BTC, TRAILING_ABSOLUTE, false,
                    d("1"), d("2"), d("12"));
            recovered.saveSpotOrder(absolute);
            recovered.processSpotOrders(BTC, d("15"), null);
            recovered.processSpotOrders(BTC, d("13"), null);
            amount("123", recovered.freeUsdt(player));
            amount("0", recovered.spotBalance(player, BTC));
            recovered.setSpotLimit(UUID.randomUUID(), player, BTC, d("1"));
            reject(() -> recovered.spotTrade(UUID.randomUUID(), player, BTC, true, d("2"), d("10"), d("99")));
            recovered.spotTrade(UUID.randomUUID(), player, BTC, true, d("1"), d("10"), null);
            var take = new SpotOrder(UUID.randomUUID(), player, BTC, TAKE_PROFIT, false, d("1"), d("15"), d("10"));
            recovered.saveSpotOrder(take);
            recovered.processSpotOrders(BTC, d("14.99"), null);
            require(recovered.spotOrders(player).size() == 1);
            recovered.processSpotOrders(BTC, d("15"), null);
            amount("128", recovered.freeUsdt(player));
            amount("0", recovered.spotBalance(player, BTC));
            recovered.spotTrade(UUID.randomUUID(), player, BTC, true, d("1"), d("10"), null);
            recovered.apply(UUID.randomUUID(), SET, player, null, ExchangeRates.MAX_USDT);
            recovered.spotTrade(UUID.randomUUID(), player, BTC, false, d("1"), d("10"), null);
            amount("10", recovered.balance(player).pending());
            require(recovered.balance(player).available().compareTo(ExchangeRates.MAX_USDT) == 0);
        }
        verifyTokenTransferStatistics();
        verifyExactSettlementBounds();
        System.out.println("Spot settlement, reservations, cancellation, offline execution and journal replay passed.");
    }

    private static void verifyTokenTransferStatistics() throws IOException {
        var file = Files.createTempDirectory("projecte-crypto-portfolio-").resolve("ledger.journal");
        UUID sender = UUID.randomUUID(), recipient = UUID.randomUUID();
        try (var ledger = new UsdtLedger(file)) {
            ledger.apply(UUID.randomUUID(), SET, sender, null, d("50"));
            ledger.spotTrade(UUID.randomUUID(), sender, BTC, true, d("2"), d("10"), d("8"));
            ledger.transferAsset(UUID.randomUUID(), sender, recipient, BTC, d("1"));
            amount("2", ledger.serverSpotHoldings(BTC));
            amount("10", ledger.spotCostBasis(sender, BTC));
            amount("10", ledger.spotCostBasis(recipient, BTC));
            reject(() -> ledger.transferAsset(UUID.randomUUID(), sender, recipient, BTC, d("2")));
        }
        try (var ledger = new UsdtLedger(file)) {
            ledger.spotTrade(UUID.randomUUID(), recipient, BTC, false, d("1"), d("15"), null);
            var stats = ledger.stats(recipient);
            amount("5", stats.realized());
            amount("15", stats.turnover());
            require(stats.wins() == 1 && stats.exits() == 1);
            amount("1", ledger.serverSpotHoldings(BTC));
        }
    }

    private static void verifyExactSettlementBounds() throws IOException {
        var file = Files.createTempDirectory("projecte-crypto-spot-bounds-").resolve("ledger.journal");
        UUID player = UUID.randomUUID();
        try (var ledger = new UsdtLedger(file)) {
            ledger.apply(UUID.randomUUID(), SET, player, null, ExchangeRates.MAX_USDT);
            var tooLarge = new SpotOrder(UUID.randomUUID(), player, BTC, LIMIT, true,
                    d("1"), SpotMath.MAX_BUY_USDT.add(d("0.00000001")), BigDecimal.ONE);
            reject(() -> ledger.saveSpotOrder(tooLarge));
            require(ledger.spotOrders(player).isEmpty());
            amount(ExchangeRates.MAX_USDT.toPlainString(),ledger.freeUsdt(player));

            var atLimit = new SpotOrder(UUID.randomUUID(), player, BTC, LIMIT, true,
                    d("1"), SpotMath.MAX_BUY_USDT, BigDecimal.ONE);
            ledger.saveSpotOrder(atLimit);
            ledger.processSpotOrders(BTC, SpotMath.MAX_BUY_USDT,d("8"));
            require(ledger.spotOrders(player).isEmpty());
            amount("1",ledger.spotBalance(player,BTC));
            amount(ExchangeRates.MAX_USDT.subtract(SpotMath.MAX_BUY_USDT).toPlainString(),ledger.freeUsdt(player));

            var tinyPriceFraction=d("5.000000004");
            var before=ledger.freeUsdt(player);
            amount("5.00000001", ledger.spotTrade(UUID.randomUUID(),player,BTC,true,BigDecimal.ONE,tinyPriceFraction,d("8")));
            amount("5", ledger.spotTrade(UUID.randomUUID(),player,BTC,false,BigDecimal.ONE,tinyPriceFraction,null));
            amount(before.subtract(d("0.00000001")).toPlainString(), ledger.freeUsdt(player));
        }
        try(var recovered=new UsdtLedger(file)){
            require(recovered.spotOrders(player).isEmpty());
            amount("1",recovered.spotBalance(player,BTC));
            amount(ExchangeRates.MAX_USDT.subtract(SpotMath.MAX_BUY_USDT).subtract(d("0.00000001")).toPlainString(),
                    recovered.freeUsdt(player));
        }
        var cap=SpotMath.buyQuantityCap(ExchangeRates.MAX_USDT,d("3"));
        require(SpotMath.settle(cap.multiply(d("3")),true).compareTo(SpotMath.MAX_BUY_USDT)<=0);
        require(SpotMath.settle(cap.add(d("0.00000001")).multiply(d("3")),true).compareTo(SpotMath.MAX_BUY_USDT)>0);
    }

    private static BigDecimal d(String text) {
        return new BigDecimal(text);
    }

    private static void amount(String expected, BigDecimal actual) {
        if (actual.compareTo(d(expected)) != 0) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }

    private static void require(boolean condition) {
        if (!condition) {
            throw new AssertionError("Unexpected order state");
        }
    }

    private static void reject(Operation action) throws IOException {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Expected the trade to be rejected");
    }

    private interface Operation {
        void run() throws IOException;
    }
}

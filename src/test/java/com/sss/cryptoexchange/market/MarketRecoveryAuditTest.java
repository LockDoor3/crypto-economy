package com.sss.cryptoexchange.market;

import com.sss.cryptoexchange.economy.MarketAsset;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.sss.cryptoexchange.economy.MarketAsset.BTC;
import static com.sss.cryptoexchange.economy.MarketAsset.ETH;
import static com.sss.cryptoexchange.economy.MarketAsset.SOL;

/** No network, no world. Feed deterministic timestamps into the real publication path. */
public final class MarketRecoveryAuditTest {
    private static int checks;
    private static void require(boolean valid, String message) {
        checks++;
        if (!valid) throw new AssertionError(message);
    }

    private static MarketData.Quote tick(String price, Instant timestamp) {
        var value = new BigDecimal(price);
        return new MarketData.Quote(value, BigDecimal.ZERO, value, value, BigDecimal.ZERO, timestamp);
    }

    private static void price(MarketData.Quote quote, String expected) {
        require(quote != null && quote.price().compareTo(new BigDecimal(expected)) == 0,
                "Expected " + expected + ", got " + quote);
    }

    private static void pairs(MarketData market, String fieldName, Instant timestamp,
                              Map<MarketAsset, MarketData.PairStatus> assets) throws Exception {
        var field = MarketData.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        var constructor = field.getType().getDeclaredConstructor(Instant.class, Map.class);
        constructor.setAccessible(true);
        field.set(market, constructor.newInstance(timestamp, assets));
    }

    private static void futures(MarketData market, String fieldName, Instant timestamp,
                                MarketAsset asset) throws Exception {
        var priceClass = Class.forName(MarketData.class.getName() + "$TimedPrice");
        var constructor = priceClass.getDeclaredConstructor(BigDecimal.class, Instant.class);
        constructor.setAccessible(true);
        var field = MarketData.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(market, Map.of(asset, constructor.newInstance(BigDecimal.valueOf(100), timestamp)));
    }

    private static void recovery(MarketData market, Instant now) throws Exception {
        pairs(market, "pairs", now, Map.of(BTC, MarketData.PairStatus.TRADING, ETH, MarketData.PairStatus.TRADING));
        pairs(market, "futuresPairs", now, Map.of(SOL, MarketData.PairStatus.TRADING));
        futures(market, "futuresMarks", now, SOL); // a usable mark alone can trigger liquidation
        var spotEvents = new ArrayList<Set<MarketAsset>>();
        var futureEvents = new ArrayList<Set<MarketAsset>>();
        market.onQuotes(assets -> spotEvents.add(Set.copyOf(assets)));
        // Register while the cached marks are seeded; onFuturesQuotes's initial callback
        // belongs to the normal constructor contract, not the recovery event.
        market.onFuturesQuotes(assets -> futureEvents.add(Set.copyOf(assets)));
        futureEvents.clear();
        market.acceptSpotQuotes(Map.of(BTC, tick("100", now), ETH, tick("200", now)), now);
        require(spotEvents.isEmpty() && futureEvents.isEmpty(), "First confirmation is still frozen");
        require(market.liveTradeQuote(BTC, now) == null, "Orders cannot execute after first sample");
        var second = now.plusSeconds(1);
        market.acceptSpotQuotes(Map.of(BTC, tick("100", second), ETH, tick("200", second)), second);
        price(market.liveTradeQuote(BTC, second), "100");
        require(spotEvents.equals(List.of(Set.of(BTC, ETH))), "Recovery must check every usable spot pair exactly once");
        require(futureEvents.equals(List.of(Set.of(SOL))), "Recovery must also check usable futures even if unchanged");
        var third = now.plusSeconds(2);
        market.acceptSpotQuotes(Map.of(BTC, tick("100", third), ETH, tick("200", third)), third);
        require(spotEvents.size() == 1 && futureEvents.size() == 1, "Stable live prices are not a second recovery");

        // No API reads/UI polls were made while disconnected. Publication must itself detect
        // expired old quotes and require two confirmations rather than relying on a UI poll.
        var again = now.plusSeconds(20);
        futures(market, "futuresMarks", again, SOL);
        market.acceptSpotQuotes(Map.of(BTC, tick("100", again), ETH, tick("200", again)), again);
        require(market.liveTradeQuote(BTC, again) == null, "First response after expiry must freeze again");
        require(spotEvents.size() == 1 && futureEvents.size() == 1, "No premature order or position processing");
        var confirmed = again.plusSeconds(1);
        market.acceptSpotQuotes(Map.of(BTC, tick("100", confirmed), ETH, tick("200", confirmed)), confirmed);
        require(spotEvents.equals(List.of(Set.of(BTC, ETH), Set.of(BTC, ETH))), "Second outage gets its own single replay");
        require(futureEvents.equals(List.of(Set.of(SOL), Set.of(SOL))), "Second outage also replays futures");
        market.acceptSpotQuotes(Map.of(BTC, tick("100", confirmed), ETH, tick("200", confirmed)), confirmed);
        require(spotEvents.size() == 2 && futureEvents.size() == 2, "Unchanged responses never cause duplicate recovery");
    }

    private static void lateResponses(MarketData market, Path cache, Instant now) throws Exception {
        pairs(market, "pairs", now, Map.of(BTC, MarketData.PairStatus.TRADING, ETH, MarketData.PairStatus.TRADING));
        var events = new ArrayList<Set<MarketAsset>>();
        market.onQuotes(assets -> events.add(Set.copyOf(assets)));
        var btc = tick("120", now);
        var eth = tick("220", now);
        market.acceptSpotQuotes(Map.of(BTC, btc, ETH, eth), now);
        market.acceptSpotQuotes(Map.of(BTC, btc, ETH, eth), now);
        price(market.liveTradeQuote(BTC, now), "120");
        require(events.size() == 1, "One initial replay");
        market.acceptSpotQuotes(Map.of(BTC, tick("95", now.minusSeconds(4)), ETH, eth), now);
        price(market.liveTradeQuote(BTC, now), "120");
        require(Files.readString(cache).contains("\"BTC\":\"120\""), "Fallback cannot regress to a delayed price");
        require(events.size() == 1, "A delayed tick must not trigger orders at an obsolete price");
        market.acceptSpotQuotes(Map.of(BTC, tick("96", now), ETH, eth), now);
        price(market.liveTradeQuote(BTC, now), "120");
        require(events.size() == 1, "Identical timestamp with conflicting price is not new evidence");
        market.acceptSpotQuotes(Map.of(ETH, eth), now);
        price(market.liveTradeQuote(BTC, now), "120"); // Missing response preserves the same bounded, already confirmed price.
        market.acceptSpotQuotes(Map.of(BTC, tick("99", now.minusSeconds(1)), ETH, eth), now);
        price(market.liveTradeQuote(BTC, now), "120");
        require(Files.readString(cache).contains("\"BTC\":\"120\""), "Missing pair followed by delayed response cannot rewind fallback");

        var later = now.plusSeconds(1);
        market.acceptSpotQuotes(Map.of(BTC, tick("150", later.plusSeconds(6)), ETH, tick("220", later)), later);
        require(market.liveTradeQuote(BTC, later) == null, "Future-dated responses do not authorize execution");
        require(Files.readString(cache).contains("\"BTC\":\"120\""), "Future-dated responses do not poison fallback");
        market.acceptSpotQuotes(Map.of(BTC, tick("125", later), ETH, tick("220", later)), later);
        price(market.liveTradeQuote(BTC, later), "125");
        require(Files.readString(cache).contains("\"BTC\":\"125\""), "A genuinely newer quote updates the fallback");
        int before = events.size();
        var laterStill = later.plusSeconds(1);
        market.acceptSpotQuotes(Map.of(BTC, tick("126", laterStill), ETH, tick("220", laterStill)), laterStill);
        price(market.liveTradeQuote(BTC, laterStill), "126");
        require(events.size() == before + 1 && events.get(before).equals(Set.of(BTC)), "Normal live price change still checks affected pair");
    }

    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("eco-market-recovery");
        var supply = dir.resolve("supply.json");
        var cache = dir.resolve(com.sss.cryptoeconomy.WorldDataPaths.LAST_SPOT);
        var toggle = new AtomicBoolean(true);
        var settings = new MarketData.Settings(1000, 10000, 3600, 300);
        var now = Instant.parse("2026-01-01T10:00:00Z");
        try {
            try (var market = new MarketData(supply, settings, toggle::get, false)) {
                recovery(market, now);
            }
            Files.deleteIfExists(cache);
            try (var market = new MarketData(supply, settings, toggle::get, false)) {
                lateResponses(market, cache, now);
                toggle.set(false);
                require(market.liveTradeQuote(BTC, now) == null, "Static price cannot fill a pending live order");
                price(market.tradeQuote(BTC, now), "47101.582");
                toggle.set(true);
                require(market.liveTradeQuote(BTC, Instant.now()) == null, "Mode switch invalidates all live quotes");
                require(market.tradeQuote(BTC, Instant.now()) == null, "Existing policy forbids trades while live reconnects");
            }
        } finally {
            Files.deleteIfExists(cache.resolveSibling(cache.getFileName() + ".tmp"));
            Files.deleteIfExists(cache);
            Files.deleteIfExists(dir);
        }
        System.out.println("MarketRecoveryAuditTest passed: " + checks + " checks; replay, monotonic quotes, static/frozen isolation.");
    }
}

package com.sss.cryptoexchange.market;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.sss.cryptoexchange.economy.MarketAsset;

import java.math.BigDecimal;
import java.net.http.HttpHeaders;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;

/** Offline provider fixtures. In a partially healthy batch one symbol/market cannot attest another. */
public final class MarketQuoteIsolationRegressionTest {
    private static final Instant START = Instant.parse("2026-03-01T12:00:00Z");
    private static final Duration GRACE = Duration.ofSeconds(10);
    // Feed spellings/contract units are independent of the production lookup under test.
    private static final String[] COINS =
            "BTC ETH BNB SOL XRP DOGE TRX ADA AVAX LINK LTC DOT GRAM SHIB UNI ATOM AAVE SUI PEPE XLM".split(" ");
    private static final List<MarketAsset> ALL = new ArrayList<>();
    static {
        for (String coin : COINS) ALL.add(MarketAsset.valueOf(coin));
    }

    public static void main(String[] args) throws Exception {
        check(EnumSet.copyOf(ALL).equals(EnumSet.allOf(MarketAsset.class)), "fixture coverage changed");
        for (int pass = 0; pass < 4; pass++) verifyPartialResponse(pass);
        System.out.println("MarketQuoteIsolationRegressionTest: 20 assets x 4 partial-feed rotations passed (offline).");
    }

    private static void verifyPartialResponse(int pass) throws Exception {
        var oldTrade = START.minusSeconds(45);
        var primary = MarketData.parseQuotes(spotRows(oldTrade, -1, false));
        var spotCache = new MarketData.SpotProofCache();
        spotCache.begin(1L);
        spotCache.update(primary, ALL, MarketData.parseQuotes(spotRows(START, -1, false)), START, GRACE);
        var boundary = spotCache.attach(primary, START.plus(GRACE), GRACE);
        var expired = spotCache.attach(primary, START.plus(GRACE).plusMillis(1), GRACE);
        for (var asset : ALL) {
            check(START.equals(boundary.get(asset).verifiedAt()), asset + ": grace boundary");
            check(expired.get(asset).verifiedAt() == null, asset + ": grace cannot slide");
        }

        // At t+11s some rows recover but others do not. Rows arrive in reverse order.
        var next = START.plusSeconds(11);
        spotCache.update(primary, ALL, MarketData.parseQuotes(spotRows(next, pass, true)), next, GRACE);
        var contradicted = spotCache.contradicted(primary);
        var spot = spotCache.attach(primary, next, GRACE);
        var lastBefore = futureBatch(START, oldTrade, -1, false);
        var markBefore = futureBatch(START, START, -1, true);
        var last = MarketData.newestFutures(lastBefore, futureBatch(next, oldTrade, pass, false), next);
        var mark = MarketData.newestFutures(markBefore, futureBatch(next, next, pass, true), next);

        for (int i = 0; i < ALL.size(); i++) {
            var asset = ALL.get(i);
            int group = (i + pass) % 4;
            // Group 0: missing spot; 1: missing futures last; 2: missing mark;
            // 3: newer contradictory spot trade id, even though its price is unchanged.
            var quote = spot.get(asset);
            check(quote.tradeTime().equals(oldTrade) && quote.price().compareTo(price(i)) == 0,
                    asset + ": primary price and transaction time");
            check((group == 0 || group == 3 ? oldTrade : next).equals(quote.time()),
                    asset + ": another row/market must not revive spot");
            check(contradicted.contains(asset) == (group == 3), asset + ": contradiction leaks across rows");
            var l = last.get(asset);
            var m = mark.get(asset);
            check(l.tradeTime().equals(oldTrade) && l.value().compareTo(price(i)) == 0, asset + ": last scale/history");
            check(l.time().equals(group == 1 ? START : next), asset + ": last confirmation leaked");
            check(m.time().equals(group == 2 ? START : next), asset + ": mark confirmation leaked");
            check(m.value().compareTo(price(i).add(BigDecimal.ONE)) == 0, asset + ": mark/last conflated");
        }
    }

    private static String spotRows(Instant measured, int pass, boolean reverse) {
        var rows = new JsonArray();
        for (int j = 0; j < COINS.length; j++) {
            int i = reverse ? COINS.length - 1 - j : j;
            int group = pass < 0 ? -1 : (i + pass) % 4;
            if (group == 0) continue;
            var row = new JsonObject();
            row.addProperty("symbol", COINS[i] + "USDT");
            for (String key : List.of("lastPrice", "highPrice", "lowPrice")) row.addProperty(key, price(i));
            row.addProperty("volume", 5);
            row.addProperty("priceChangePercent", 0);
            row.addProperty("lastId", 50 + i + (group == 3 ? 1 : 0));
            row.addProperty("closeTime", measured.toEpochMilli());
            rows.add(row);
        }
        return rows.toString();
    }

    private static Map<MarketAsset, MarketData.TimedPrice> futureBatch(Instant origin, Instant event,
                                                                     int pass, boolean marks) throws Exception {
        var rows = new JsonArray();
        String key = marks ? "markPrice" : "price";
        for (int j = COINS.length - 1; j >= 0; j--) {
            int group = pass < 0 ? -1 : (j + pass) % 4;
            if (group == (marks ? 2 : 1)) continue;
            boolean bundled = COINS[j].equals("SHIB") || COINS[j].equals("PEPE");
            var row = new JsonObject();
            row.addProperty("symbol", (bundled ? "1000" : "") + COINS[j] + "USDT");
            var unit = price(j).add(marks ? BigDecimal.ONE : BigDecimal.ZERO);
            row.addProperty(key, bundled ? unit.movePointRight(3) : unit);
            row.addProperty("time", event.toEpochMilli());
            rows.add(row);
        }
        var headers = HttpHeaders.of(Map.of(
                "Date", List.of(DateTimeFormatter.RFC_1123_DATE_TIME.format(origin.atZone(ZoneOffset.UTC))),
                "Cache-Control", List.of("no-store, must-revalidate, no-cache"),
                "X-Cache", List.of("Miss from cloudfront")), (name, value) -> true);
        var receipt = origin.plusMillis(350);
        var proof = MarketData.verifiedSnapshotTime(headers, origin.minusMillis(100), receipt);
        return MarketData.verifiedFuturesSnapshot(MarketData.parseFuturesPrices(rows.toString(), key), proof, receipt, marks);
    }

    private static BigDecimal price(int index) {
        return BigDecimal.valueOf(index + 1, 7);
    }

    private static void check(boolean ok, String why) {
        if (!ok) throw new AssertionError(why);
    }
}

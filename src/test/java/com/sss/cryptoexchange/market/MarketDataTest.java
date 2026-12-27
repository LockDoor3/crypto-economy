package com.sss.cryptoexchange.market;

import com.sss.cryptoexchange.economy.MarketAsset;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

import static com.sss.cryptoexchange.economy.MarketAsset.*;

public final class MarketDataTest {
    public static void main(String[] args) throws Exception {
        checkParsers();
        checkFilteredMetadata();
        checkMarketBodyDecoding();
        checkSpotRouteFailover();
        checkRollingProofs();
        checkRollingPublication();
        checkFuturesSnapshotProof();
        if (args.length == 1 && args[0].equals("live")) {
            checkLiveFeeds();
        } else if (args.length == 1 && args[0].equals("live-all")) {
            checkAllLiveFeeds();
        }
    }

    private static void checkParsers() {
        var pairs = MarketData.parsePairs("""
                {"symbols":[{"symbol":"BTCUSDT","status":"TRADING"},
                            {"symbol":"GRAMUSDT","status":"BREAK"}]}
                """);
        require(pairs.get(BTC) == MarketData.PairStatus.TRADING, "active pair");
        require(pairs.get(GRAM) == MarketData.PairStatus.PAUSED, "temporary suspension");
        require(pairs.get(SHIB) == MarketData.PairStatus.DELISTED, "missing from successful listing");
        reject(() -> MarketData.parsePairs("{\"symbols\":[]}"));
        reject(() -> MarketData.parsePairs("{\"code\":429}"));

        String payload = """
                [{"symbol":"BTCUSDT","lastPrice":"100","highPrice":"120","lowPrice":"90",
                  "volume":"50","priceChangePercent":"-0.5","closeTime":100000}]
                """;
        var quote = MarketData.parseQuotes(payload).get(BTC);
        amount("100", quote.price());
        amount("-0.5", quote.changePercent());
        require(MarketData.fresh(quote.time(), Instant.ofEpochMilli(105000)), "freshness boundary");
        require(!MarketData.fresh(quote.time(), Instant.ofEpochMilli(105001)), "stale quote");
        require(!MarketData.fresh(quote.time(), Instant.ofEpochMilli(94999)), "clock skew boundary");
        reject(() -> MarketData.parseQuotes(payload.replace("\"100\"", "\"NaN\"")));
        reject(() -> MarketData.parseQuotes(payload.replace("\"100\"", "\"121\"")));
        var supply = MarketData.parseSupplies("""
                [{"id":"the-open-network","circulating_supply":2900385278.502892,"market_cap":2700000000},
                 {"id":"bitcoin","circulating_supply":null,"market_cap":1}]
                """);
        amount("2900385278.502892", supply.get(GRAM).circulating());
        require(!supply.containsKey(BTC), "missing supply");
        reject(() -> MarketData.parseSupplies("[]"));

        var futures = MarketData.parseFutures("""
                [{"symbol":"1000SHIBUSDT","price":"0.012","time":100000},
                 {"symbol":"1000PEPEUSDT","price":"0.021","time":99999}]
                """, """
                [{"symbol":"1000SHIBUSDT","markPrice":"0.011","time":99998},
                 {"symbol":"1000PEPEUSDT","markPrice":"0.020","time":100003}]
                """);
        amount("0.000012", futures.get(SHIB).price());
        amount("0.000011", futures.get(SHIB).markPrice());
        amount("0.000020", futures.get(PEPE).markPrice());
        require(futures.get(SHIB).time().toEpochMilli() == 99998, "older feed timestamp");
        String candles = """
                [[100000,"5","7","4","6","10",100999],[101000,"6","6","4","5","20",101999]]
                """;
        var parsedCandles = MarketData.parseCandles(candles, 1000);
        amount("0.006", parsedCandles.get(0).close());
        amount("10000", parsedCandles.get(0).volume());
        reject(() -> MarketData.parseCandles(candles.replace("\"7\"", "\"3\"")));
        System.out.println("Market parsing, supply, staleness, delisting and contract normalization passed.");
    }

    private static void checkFilteredMetadata() throws Exception {
        var symbols = java.util.Arrays.stream(MarketAsset.values())
                .map(MarketAsset::binanceSpotSymbol).sorted().toList();
        var calls = new java.util.ArrayList<java.util.List<String>>();
        MarketData.MetadataFetcher good = url -> {
            var requested = requestedSymbols(url);
            calls.add(requested);
            return metadata(requested, null);
        };
        var all = MarketData.fetchSpotMetadata(good);
        require(calls.size() == 1 && calls.get(0).equals(symbols), "one filtered query, all configured pairs");
        require(all.size() == symbols.size() && all.values().stream()
                .allMatch(s -> s == MarketData.PairStatus.TRADING), "full filtered listing");
        calls.clear();
        var removed = MarketData.fetchSpotMetadata(url -> {
            var requested = requestedSymbols(url);
            calls.add(requested);
            if (requested.contains(GRAM.binanceSpotSymbol()))
                throw new MarketData.ProviderError(400, "{\"code\":-1121}");
            return metadata(requested, SHIB.binanceSpotSymbol());
        });
        require(removed.get(GRAM) == MarketData.PairStatus.DELISTED, "specific invalid symbol isolated");
        require(removed.get(SHIB) == MarketData.PairStatus.PAUSED, "suspended symbol preserved");
        require(removed.get(BTC) == MarketData.PairStatus.TRADING, "other pairs remain tradable");
        require(calls.size() > 1 && calls.size() <= 13 && calls.stream().allMatch(symbols::containsAll),
                "bounded fallback, never query unrelated assets");
        calls.clear();
        var partial = MarketData.fetchSpotMetadata(url -> {
            var requested = requestedSymbols(url);
            calls.add(requested);
            return metadata(requested.size() == 1 ? requested : requested.stream()
                    .filter(s -> !s.equals(BTC.binanceSpotSymbol())).toList(), null);
        });
        require(calls.size() == 2 && calls.get(1).equals(java.util.List.of(BTC.binanceSpotSymbol())),
                "missing filtered row checked individually");
        require(partial.get(BTC) == MarketData.PairStatus.TRADING, "partial response not false delisting");
        for (int status : new int[]{400, 403, 429, 500}) {
            calls.clear();
            try {
                MarketData.fetchSpotMetadata(url -> {
                    calls.add(requestedSymbols(url));
                    throw new MarketData.ProviderError(status, "{\"code\":-1000}");
                });
                throw new AssertionError("provider error accepted");
            } catch (java.io.IOException expected) {
                require(calls.size() == 1, "ordinary failures must not split or delist");
            }
        }
        System.out.println("Filtered spot metadata: 20 pairs, bounded invalid-symbol fallback, partial response and failure checks passed.");
    }

    private static void checkSpotRouteFailover() throws Exception {
        String source = "https://data-api.binance.vision/api/v3/";
        String alternate = "https://api.binance.com/api/v3/";
        String suffix = "ticker/24hr?symbols=%5B%22BTCUSDT%22%5D";
        String primary = source + suffix, backup = alternate + suffix;
        String body = "[{\"symbol\":\"BTCUSDT\"}]";
        var route = new MarketData.SpotRoute();
        var calls = new java.util.ArrayList<String>();
        String switched = route.fetch(primary, 0, url -> {
            calls.add(url);
            if (url.equals(primary)) throw new java.net.http.HttpTimeoutException("request timed out");
            return body;
        });
        require(switched.equals(body) && calls.equals(java.util.List.of(primary, backup)), "one exact official failover");
        calls.clear();
        route.fetch(primary, 0, url -> { calls.add(url); return body; });
        require(calls.equals(java.util.List.of(backup)), "successful alternate stays active");
        calls.clear();
        route.fetch(primary, 0, url -> {
            calls.add(url);
            if (url.equals(backup)) throw new java.net.SocketException("Connection reset");
            return body;
        });
        require(calls.equals(java.util.List.of(backup, primary)), "alternate transport failback once");
        calls.clear();
        try {
            route.fetch(primary, 0, url -> { calls.add(url); throw new java.net.http.HttpTimeoutException("no response"); });
            throw new AssertionError("both hosts failed");
        } catch (java.net.http.HttpTimeoutException expected) {
            require(calls.equals(java.util.List.of(primary, backup)), "both hosts fail bounded to one retry");
        }
        for (int status : new int[]{400, 403, 418, 429, 451, 500}) {
            route.reset(0);
            calls.clear();
            try {
                route.fetch(primary, 0, url -> { calls.add(url); throw new MarketData.ProviderError(status, "{\"code\":-1000}"); });
                throw new AssertionError("provider failure accepted");
            } catch (MarketData.ProviderError expected) {
                require(calls.equals(java.util.List.of(primary)), "provider response never causes failover");
            }
            if (status == 403 || status == 451) {
                calls.clear();
                try {
                    route.fetch(primary, 0, url -> { calls.add(url); throw new java.net.http.HttpTimeoutException("timeout after restriction"); });
                    throw new AssertionError("restricted route retried");
                } catch (java.net.http.HttpTimeoutException expected) {
                    require(calls.equals(java.util.List.of(primary)), "explicit restriction disables alternate for this generation");
                }
            }
        }
        for (var failure : java.util.List.of(new java.io.IOException("Invalid gzip response"),
                new javax.net.ssl.SSLHandshakeException("certificate validation failed"),
                new java.io.IOException("Market mode changed"), new java.io.IOException("Market request cancelled"))) {
            route.reset(0);
            calls.clear();
            try {
                route.fetch(primary, 0, url -> { calls.add(url); throw failure; });
                throw new AssertionError("non-transport failure accepted");
            } catch (java.io.IOException expected) {
                require(calls.equals(java.util.List.of(primary)), "bad response/security/cancellation never reroutes");
            }
        }
        route.reset(0);
        calls.clear();
        try {
            route.fetch(primary, 0, url -> {
                calls.add(url);
                if (url.equals(primary)) throw new java.net.http.HttpTimeoutException("primary timeout");
                return "{\"error\":true}";
            });
            throw new AssertionError("incorrect alternate JSON accepted");
        } catch (java.io.IOException expected) {
            require(calls.equals(java.util.List.of(primary, backup)), "malformed alternate not accepted");
        }
        calls.clear();
        route.fetch(primary, 0, url -> { calls.add(url); return body; });
        require(calls.equals(java.util.List.of(primary)), "invalid alternate never becomes active");
        calls.clear();
        try {
            route.fetch(primary, 0, url -> {
                calls.add(url); route.reset(1); throw new java.net.http.HttpTimeoutException("old response");
            });
            throw new AssertionError("old generation rerouted");
        } catch (java.io.IOException expected) {
            require(calls.equals(java.util.List.of(primary)), "mode change cancels failover");
        }
        calls.clear();
        route.fetch(primary, 1, url -> { calls.add(url); return body; });
        require(calls.equals(java.util.List.of(primary)), "new generation starts on original");
        System.out.println("Official Spot route: exact retry, sticky/failback, restrictions, malformed response, timeout and generation checks passed.");
    }

    private static void checkMarketBodyDecoding() throws Exception {
        byte[] json = "{\"symbol\":\"BTCUSDT\",\"price\":\"1.23\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        String original = new String(json, java.nio.charset.StandardCharsets.UTF_8);
        require(MarketData.decodeMarketBody(json, "").equals(original), "normal identity with no encoding");
        require(MarketData.decodeMarketBody(json, "identity").equals(original), "explicit identity");
        var gzip = compressMarketBody(json);
        require(MarketData.decodeMarketBody(gzip, "gzip").equals(original), "gzip preserves exact JSON");
        require(MarketData.decodeMarketBody(gzip, "GZIP").equals(original), "case-insensitive encoding");
        byte[] oversized = new byte[8 * 1024 * 1024 + 1];
        for (int i = 0; i < 4; i++) {
            byte[] body = switch (i) { case 0, 1 -> json; case 2 -> oversized; default -> compressMarketBody(oversized); };
            String coding = switch (i) { case 0 -> "gzip"; case 1 -> "br"; case 2 -> "identity"; default -> "gzip"; };
            try {
                MarketData.decodeMarketBody(body, coding);
                throw new AssertionError("Malformed or oversized provider response accepted");
            } catch (java.io.IOException expected) {}
        }
        System.out.println("Market gzip/identity exact JSON, malformed and decoded size bound checks passed.");
    }

    private static byte[] compressMarketBody(byte[] raw) throws java.io.IOException {
        var output = new java.io.ByteArrayOutputStream();
        try (var stream = new java.util.zip.GZIPOutputStream(output)) { stream.write(raw); }
        return output.toByteArray();
    }

    private static java.util.List<String> requestedSymbols(String url) {
        var uri = java.net.URI.create(url);
        require(uri.getHost().equals("data-api.binance.vision") && uri.getPath().equals("/api/v3/exchangeInfo"),
                "spot metadata endpoint");
        String query = uri.getRawQuery();
        require(query != null && query.startsWith("symbols=") && query.endsWith("&showPermissionSets=false"),
                "compact filtered metadata, no full-market request");
        var parsed = com.google.gson.JsonParser.parseString(
                java.net.URLDecoder.decode(query.substring("symbols=".length(),query.indexOf('&')),
                        java.nio.charset.StandardCharsets.UTF_8))
                .getAsJsonArray();
        var list = new java.util.ArrayList<String>();
        for (var entry : parsed) list.add(entry.getAsString());
        return list;
    }

    private static String metadata(java.util.List<String> requested, String paused) {
        var arr = new com.google.gson.JsonArray();
        for (String symbol : requested) {
            var row = new com.google.gson.JsonObject();
            row.addProperty("symbol", symbol);
            row.addProperty("status", symbol.equals(paused) ? "BREAK" : "TRADING");
            arr.add(row);
        }
        var root = new com.google.gson.JsonObject();
        root.add("symbols", arr);
        return root.toString();
    }

    private static void checkRollingProofs() {
        var now = Instant.ofEpochMilli(100_000);
        var age = java.time.Duration.ofSeconds(10);
        var primary = new MarketData.Quote(new BigDecimal("0.95"), BigDecimal.ONE, BigDecimal.TEN,
                new BigDecimal("0.01"), BigDecimal.valueOf(37), now.minusSeconds(30), 123L, null);
        var rolling = new MarketData.Quote(new BigDecimal("0.950"), BigDecimal.ZERO, BigDecimal.ONE,
                new BigDecimal("0.02"), BigDecimal.valueOf(38), now.minusMillis(300), 123L, null);
        var others = new MarketData.Quote(BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ONE,
                BigDecimal.ONE, BigDecimal.ONE, now, 456L, null);
        var cache = new MarketData.SpotProofCache();
        cache.begin(1);
        var samples = java.util.Map.of(ATOM, primary, BTC, others);
        require(cache.needed(samples, now, age).equals(java.util.List.of(ATOM)), "only quiet assets verified");
        cache.update(samples, java.util.List.of(ATOM), java.util.Map.of(ATOM, rolling), now, age);
        var result = cache.attach(samples, now, age).get(ATOM);
        require(result.time().equals(rolling.tradeTime()), "provider timestamp, not receipt");
        require(result.tradeTime().equals(primary.tradeTime()), "primary trade observation retained");
        amount("0.95", result.price());
        amount("1", result.changePercent());
        amount("37", result.volume());
        require(cache.needed(samples, now.plusSeconds(2), age).isEmpty(), "3s grouped rate cap");
        require(cache.needed(samples, now.plusSeconds(5), age).equals(java.util.List.of(BTC, ATOM)), "both rows reaching the pre-expiry threshold are reverified");
        cache.update(samples, java.util.List.of(ATOM), java.util.Map.of(ATOM, rolling), now.plusSeconds(5), age);
        require(cache.attach(samples, now.plusSeconds(5), age).get(ATOM).time().equals(rolling.tradeTime()),
                "duplicate provider timestamp never extended");
        require(cache.attach(samples, now.plusSeconds(11), age).get(ATOM).verifiedAt() == null,
                "stale proof expires");
        long cacheGeneration = 10;
        for (var invalid : java.util.List.of(
                new MarketData.Quote(new BigDecimal("1.01"), BigDecimal.ZERO, BigDecimal.TEN,
                    BigDecimal.ONE, BigDecimal.ONE, now, 123L, null),
                new MarketData.Quote(new BigDecimal("0.95"), BigDecimal.ZERO, BigDecimal.TEN,
                    BigDecimal.ONE, BigDecimal.ONE, now, 124L, null),
                rolling.withProof(now.plusSeconds(6)),
                new MarketData.Quote(new BigDecimal("0.95"), BigDecimal.ZERO, BigDecimal.TEN,
                    BigDecimal.ONE, BigDecimal.ONE, now.plusSeconds(6), 123L, null))) {
            // Independent invalid cases use independent generation watermarks.
            cache.begin(cacheGeneration++);
            // Rolling payload uses tradeTime as actual provider timestamp; an externally
            // attached proof is never considered as a new provider timestamp.
            cache.update(samples, java.util.List.of(ATOM), java.util.Map.of(ATOM, invalid), now, age);
            var checked = cache.attach(samples, now, age).get(ATOM);
            if (invalid.tradeTime().equals(rolling.tradeTime())) {
                require(checked.time().equals(rolling.tradeTime()), "nested proof timestamp ignored");
            } else require(checked.verifiedAt() == null, "mismatched/future evidence rejected");
        }
        cache.update(samples, java.util.List.of(ATOM), java.util.Map.of(ATOM, rolling), now, age);
        cache.clear();
        require(cache.attach(samples, now, age).get(ATOM).verifiedAt() == null, "primary failure clears proof");
        cache.update(samples, java.util.List.of(ATOM), java.util.Map.of(ATOM, rolling), now, age);
        cache.needed(java.util.Map.of(BTC, others), now, age);
        require(cache.attach(samples, now, age).get(ATOM).verifiedAt() == null, "missing primary invalidates proof");
        cache.update(samples, java.util.List.of(ATOM), java.util.Map.of(ATOM, rolling), now, age);
        cache.begin(2);
        require(cache.attach(samples, now, age).get(ATOM).verifiedAt() == null, "new mode invalidates proof");
        require(MarketData.rollingSpotUrl(java.util.List.of(ATOM, SHIB)).contains("windowSize=1d&symbols="),
                "grouped rolling endpoint");
        cache.begin(100);
        cache.update(samples, java.util.List.of(ATOM), java.util.Map.of(ATOM, rolling), now, age);
        var newerId = new MarketData.Quote(BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN,
                BigDecimal.TEN, BigDecimal.ONE, now, 124L, null);
        cache.update(samples, java.util.List.of(ATOM), java.util.Map.of(ATOM, newerId), now, age);
        require(cache.contradicted(samples).contains(ATOM) && cache.attach(samples, now, age).get(ATOM).verifiedAt() == null,
                "newer affirmative rolling id invalidates old proof");
        cache.clear();
        cache.update(samples, java.util.List.of(ATOM), java.util.Map.of(ATOM, rolling), now, age);
        require(cache.contradicted(samples).contains(ATOM) && cache.attach(samples, now, age).get(ATOM).verifiedAt() == null,
                "transport failure and lagging rolling row cannot renew contradicted proof");
        require(cache.contradicted(java.util.Map.of(ATOM, newerId)).isEmpty(),
                "matching new primary clears contradiction watermark");
        System.out.println("Rolling spot proof timestamp, trade ID, stats, rate, missing and failure checks passed.");
    }

    private static void checkRollingPublication() throws Exception {
        var now = Instant.ofEpochMilli(200_000);
        var dir = Files.createTempDirectory("rolling-publication");
        var settings = new MarketData.Settings(1000, 10000, 3600, 300);
        var toggle = new java.util.concurrent.atomic.AtomicBoolean(true);
        try (var market = new MarketData(dir.resolve("supply.json"), settings, toggle::get, false)) {
            var pairsField = MarketData.class.getDeclaredField("pairs");
            pairsField.setAccessible(true);
            var constructor = pairsField.getType().getDeclaredConstructor(Instant.class, java.util.Map.class);
            constructor.setAccessible(true);
            pairsField.set(market, constructor.newInstance(now, java.util.Map.of(ATOM, MarketData.PairStatus.TRADING)));
            var liveSinceField = MarketData.class.getDeclaredField("liveSince");
            liveSinceField.setAccessible(true);
            liveSinceField.set(market, now.minusSeconds(5));
            var raw = new MarketData.Quote(BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ONE,
                    BigDecimal.ONE, BigDecimal.ONE, now.minusSeconds(30), 123L, null);
            var first = raw.withProof(now);
            market.acceptSpotQuotes(java.util.Map.of(ATOM, first), now);
            require(market.liveTradeQuote(ATOM, now) == null, "first rolling proof is not recovery");
            market.acceptSpotQuotes(java.util.Map.of(ATOM, first), now.plusSeconds(1));
            require(market.liveTradeQuote(ATOM, now.plusSeconds(1)) == null, "cached proof cannot confirm twice");
            var second = raw.withProof(now.plusSeconds(3));
            market.acceptSpotQuotes(java.util.Map.of(ATOM, second), now.plusSeconds(3));
            require(market.liveTradeQuote(ATOM, now.plusSeconds(3)) != null, "second independent rolling proof resumes");
            var cacheField = MarketData.class.getDeclaredField("spotProofs");
            cacheField.setAccessible(true);
            ((MarketData.SpotProofCache) cacheField.get(market)).clear();
            market.acceptSpotQuotes(java.util.Map.of(ATOM, raw), now.plusSeconds(4));
            require(market.liveTradeQuote(ATOM, now.plusSeconds(4)) != null, "matching primary without rolling reply retains original proof");
            market.acceptSpotQuotes(java.util.Map.of(), now.plusSeconds(5));
            require(market.liveTradeQuote(ATOM, now.plusSeconds(5)) != null, "missing row retains original proof during grace");
            // A missed primary request does not publish a new quote; existing proof
            // still has a hard ten-second lifetime measured from provider time.
            require(market.liveTradeQuote(ATOM, now.plusSeconds(12)) != null, "failed primary inside grace remains live");
            require(market.liveTradeQuote(ATOM, now.plusSeconds(13)) != null, "exact ten-second boundary remains live");
            require(market.liveTradeQuote(ATOM, now.plusSeconds(13).plusMillis(1)) == null, "no extension after grace");

            var contradictionAt = now.plusSeconds(18);
            market.acceptSpotQuotes(java.util.Map.of(ATOM, raw.withProof(contradictionAt)), contradictionAt);
            market.acceptSpotQuotes(java.util.Map.of(ATOM, raw.withProof(contradictionAt.plusSeconds(1))), contradictionAt.plusSeconds(1));
            require(market.liveTradeQuote(ATOM, contradictionAt.plusSeconds(1)) != null, "recover old quiet trade with two proofs");
            market.acceptSpotQuotes(java.util.Map.of(ATOM, raw), contradictionAt.plusSeconds(2), java.util.Set.of(ATOM));
            require(market.liveTradeQuote(ATOM, contradictionAt.plusSeconds(2)) == null, "affirmative contradiction revokes grace");
            // Recover at later timestamps and ensure rolling observation time cannot
            // suppress a genuinely newer trade whose event occurred before attestation.
            var later = now.plusSeconds(20);
            var late = raw.withProof(later);
            market.acceptSpotQuotes(java.util.Map.of(ATOM, late), later);
            market.acceptSpotQuotes(java.util.Map.of(ATOM, raw.withProof(later.plusSeconds(3))), later.plusSeconds(3));
            var newTrade = new MarketData.Quote(BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.TEN,
                    BigDecimal.TEN, BigDecimal.ONE, later.plusSeconds(2), 124L, null);
            market.acceptSpotQuotes(java.util.Map.of(ATOM, newTrade), later.plusSeconds(4));
            amount("10", market.liveTradeQuote(ATOM, later.plusSeconds(4)).price());
            toggle.set(false);
            require(market.liveTradeQuote(ATOM, later.plusSeconds(4)) == null, "mode toggle removes quote proof");
        } finally {
            Files.deleteIfExists(dir.resolve(com.sss.cryptoeconomy.WorldDataPaths.LAST_SPOT));
            Files.deleteIfExists(dir);
        }
        System.out.println("Rolling provider publication, two confirmations, grace and real trade ordering passed.");
    }

    private static void checkFuturesSnapshotProof() throws Exception {
        var now = Instant.parse("2026-12-27T13:01:56Z");
        var date = java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME.format(now.atZone(java.time.ZoneOffset.UTC));
        var valid = java.net.http.HttpHeaders.of(java.util.Map.of(
                "Date", java.util.List.of(date), "Cache-Control", java.util.List.of("no-store, must-revalidate, no-cache"),
                "X-Cache", java.util.List.of("Miss from cloudfront")), (a,b) -> true);
        require(MarketData.verifiedSnapshotTime(valid, now.minusSeconds(1), now.plusMillis(500)).equals(now),
                "confirmation uses origin Date not local receipt");
        require(MarketData.verifiedSnapshotTime(valid, now, now.plusMillis(900)).equals(now),
                "same origin Date never extends life");
        for (var bad : java.util.List.of(
                java.util.Map.of("Age", java.util.List.of("1")),
                java.util.Map.of("Date", java.util.List.of("invalid")),
                java.util.Map.of("Date", java.util.List.of("Sun, 27 Dec 2026 13:00:00 GMT")),
                java.util.Map.of("X-Cache", java.util.List.of("Hit from cloudfront")),
                java.util.Map.of("Cache-Control", java.util.List.of("max-age=300")))) {
            var h = new java.util.TreeMap<String, java.util.List<String>>(String.CASE_INSENSITIVE_ORDER);
            h.putAll(valid.map());
            h.putAll(bad);
            try {
                MarketData.verifiedSnapshotTime(java.net.http.HttpHeaders.of(h, (a,b)->true), now.minusSeconds(1), now.plusMillis(500));
                throw new AssertionError("Invalid origin proof accepted: " + bad.keySet());
            } catch (java.io.IOException expected) {}
        }
        var last = new MarketData.TimedPrice(BigDecimal.ONE, now.minusSeconds(40));
        var quiet = java.util.Map.of(ATOM, last);
        var first = MarketData.verifiedFuturesSnapshot(quiet, now, now, false);
        require(first.get(ATOM).tradeTime().equals(last.tradeTime()) && first.get(ATOM).time().equals(now),
                "quiet last price confirmed without inventing transaction");
        var mark = MarketData.verifiedFuturesSnapshot(quiet, now, now, true);
        require(mark.get(ATOM).time().equals(last.tradeTime()), "old mark never renewed by origin header");
        var second = MarketData.verifiedFuturesSnapshot(quiet, now.plusSeconds(3), now.plusSeconds(3), false);
        var published = MarketData.newestFutures(first, second, now.plusSeconds(3));
        require(published.get(ATOM).time().equals(now.plusSeconds(3)), "same exact last price renewed by new origin response");
        var late = new MarketData.TimedPrice(BigDecimal.TEN, last.tradeTime().minusSeconds(1), now.plusSeconds(4));
        var retained = MarketData.newestFutures(published, java.util.Map.of(ATOM, late), now.plusSeconds(4));
        require(retained.equals(published), "older transaction cannot rewind or renew");
        require(MarketData.newestFutures(published, java.util.Map.of(), now.plusSeconds(9)).equals(published),
                "missing asset retains original confirmation");
        var conflict = new MarketData.TimedPrice(BigDecimal.TEN, last.tradeTime(), now.plusSeconds(4));
        var rejected = MarketData.newestFutures(published, java.util.Map.of(ATOM, conflict), now.plusSeconds(4));
        require(rejected.get(ATOM).value().compareTo(BigDecimal.ONE)==0 && rejected.get(ATOM).verifiedAt()==null,
                "same-time conflicting price cannot renew old snapshot");
        var newer = new MarketData.TimedPrice(BigDecimal.TEN, last.tradeTime().plusSeconds(1), now.plusSeconds(5));
        var updated = MarketData.newestFutures(published, java.util.Map.of(ATOM, newer), now.plusSeconds(5));
        amount("10", updated.get(ATOM).value());
        require(updated.get(ATOM).tradeTime().equals(newer.tradeTime()), "new real transaction not suppressed by attestation");

        var liveNow = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        var dir = Files.createTempDirectory("futures-publication");
        var toggle = new java.util.concurrent.atomic.AtomicBoolean(true);
        var settings = new MarketData.Settings(1000, 10000, 3600, 300);
        try (var market = new MarketData(dir.resolve("supply.json"), settings, toggle::get, false)) {
            var pairsField = MarketData.class.getDeclaredField("pairs");
            var futuresField = MarketData.class.getDeclaredField("futuresPairs");
            pairsField.setAccessible(true);
            futuresField.setAccessible(true);
            var constructor = pairsField.getType().getDeclaredConstructor(Instant.class, java.util.Map.class);
            constructor.setAccessible(true);
            var trading = java.util.Map.of(ATOM, MarketData.PairStatus.TRADING);
            pairsField.set(market, constructor.newInstance(liveNow, trading));
            futuresField.set(market, constructor.newInstance(liveNow, trading));
            var liveSince = MarketData.class.getDeclaredField("liveSince");
            liveSince.setAccessible(true);
            liveSince.set(market, liveNow.minusSeconds(5));
            var spot = new MarketData.Quote(BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ONE,
                    BigDecimal.ONE, BigDecimal.ONE, liveNow.plusSeconds(3));
            market.acceptSpotQuotes(java.util.Map.of(ATOM, spot), liveNow.plusSeconds(3));
            market.acceptSpotQuotes(java.util.Map.of(ATOM, spot), liveNow.plusSeconds(3));
            var lastField = MarketData.class.getDeclaredField("futuresLast");
            var markField = MarketData.class.getDeclaredField("futuresMarks");
            lastField.setAccessible(true);
            markField.setAccessible(true);
            lastField.set(market, java.util.Map.of(ATOM, new MarketData.TimedPrice(BigDecimal.ONE, liveNow.minusSeconds(40), liveNow.plusSeconds(3))));
            markField.set(market, java.util.Map.of(ATOM, new MarketData.TimedPrice(BigDecimal.ONE, liveNow.plusSeconds(3))));
            require(market.futuresQuote(ATOM, liveNow.plusSeconds(13)) != null, "exact Futures ten-second grace");
            require(market.futuresQuote(ATOM, liveNow.plusSeconds(13).plusMillis(1)) == null, "Futures grace cannot extend on outage");
            markField.set(market, java.util.Map.of(ATOM, new MarketData.TimedPrice(BigDecimal.ONE, liveNow.minusSeconds(30))));
            require(market.futuresQuote(ATOM, liveNow.plusSeconds(4)) == null, "last confirmation cannot replace stale mark");
            toggle.set(false);
            require(market.futuresQuote(ATOM, liveNow.plusSeconds(4)) == null, "disabled market cannot execute snapshot");
            toggle.set(true);
            require(market.futuresQuote(ATOM, liveNow.plusSeconds(4)) == null, "old generation invalid after mode toggle");
        } finally {
            Files.deleteIfExists(dir.resolve(com.sss.cryptoeconomy.WorldDataPaths.LAST_SPOT));
            Files.deleteIfExists(dir);
        }
        System.out.println("Futures validated Date, independent mark, trade ordering, replay, 10-second grace and generation checks passed.");
    }

    private static void checkAllLiveFeeds() throws Exception {
        var snapshot = Files.createTempDirectory("crypto-market-all-").resolve("supply.json");
        var spot = java.util.EnumSet.noneOf(MarketAsset.class);
        var future = java.util.EnumSet.noneOf(MarketAsset.class);
        try (var service = new MarketData(snapshot)) {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(25);
            while (System.nanoTime() < deadline && (spot.size() < MarketAsset.values().length || future.size() < MarketAsset.values().length)) {
                Instant now = Instant.now();
                for (var asset : MarketAsset.values()) {
                    var quote = service.tradeQuote(asset, now);
                    if (quote != null && spot.add(asset)) System.out.println("Spot " + asset + " tradeTime=" + quote.tradeTime() + " confirmed=" + quote.time());
                    var f = service.futuresQuote(asset, now);
                    if (f != null && future.add(asset)) System.out.println("Futures " + asset + " effective time=" + f.time());
                }
                Thread.sleep(250);
            }
            require(spot.size() == MarketAsset.values().length, "all live Spot: " + spot);
            require(future.size() == MarketAsset.values().length, "all live Futures: " + future);
            checkMonthlyHistory(service, false);
            checkMonthlyHistory(service, true);
            System.out.println("Live all 20 Spot/Futures and monthly history passed.");
        }
    }

    private static void checkMonthlyHistory(MarketData service, boolean futures) throws Exception {
        var months = fetchMonthlyPage(service, 0, futures);
        require(months.size() >= 2, (futures ? "Futures" : "Spot") + " monthly candles");
        int split = months.size() / 2;
        long before = months.get(split).opened();
        var historic = fetchMonthlyPage(service, before, futures);
        require(!historic.isEmpty() && historic.get(historic.size() - 1).opened() < before,
                "monthly historical pagination excludes cursor candle");
        require(historic.get(historic.size() - 1).opened() == months.get(split - 1).opened(),
                "monthly historical pagination reaches preceding candle");
        System.out.println((futures ? "Futures" : "Spot") + " monthly first/history: "
                + months.size() + "/" + historic.size() + " candles");
    }

    private static java.util.List<MarketData.Candle> fetchMonthlyPage(MarketData service, long before, boolean futures)
            throws Exception {
        // Live fixture honors the production chart request throttle. Only the
        // explicit busy condition is retried, never a failed or malformed response.
        for (int attempt = 0; attempt < 3; attempt++) {
            Thread.sleep(1150);
            try {
                return service.candles(BTC, "1M", before, futures).get(8, TimeUnit.SECONDS);
            } catch (java.util.concurrent.ExecutionException error) {
                if (!(error.getCause() instanceof IllegalStateException busy)
                        || !"Candle retrieval is busy".equals(busy.getMessage()) || attempt == 2) throw error;
            }
        }
        throw new AssertionError("Monthly fixture exhausted busy retries");
    }

    private static void checkLiveFeeds() throws Exception {
        var snapshot = Files.createTempDirectory("projecte-crypto-market-").resolve("supply.json");
        try (var service = new MarketData(snapshot)) {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(18);
            while (System.nanoTime() < deadline
                    && (service.quote(BTC, Instant.now()) == null || service.supply(GRAM) == null
                    || service.futuresQuote(BTC, Instant.now()) == null)) {
                Thread.sleep(250);
            }
            require(service.quote(BTC, Instant.now()) != null, "live spot");
            require(service.futuresQuote(BTC, Instant.now()) != null, "live futures");
            require(service.supply(GRAM) != null && Files.isRegularFile(snapshot), "live supply snapshot");
            require(service.candles(GRAM, "1m", 0).get(8, TimeUnit.SECONDS).size() == 300, "live spot candles");
            System.out.println("Binance Spot, Binance USD-M Futures and CoinGecko live smoke checks passed.");
        }
    }

    private static void amount(String expected, BigDecimal value) {
        require(new BigDecimal(expected).compareTo(value) == 0, "amount " + expected);
    }

    private static void require(boolean value, String message) {
        if (!value) {
            throw new AssertionError(message);
        }
    }

    private static void reject(Runnable parse) {
        try {
            parse.run();
        } catch (IllegalArgumentException | IllegalStateException | NullPointerException expected) {
            return;
        }
        throw new AssertionError("Invalid payload accepted");
    }
}

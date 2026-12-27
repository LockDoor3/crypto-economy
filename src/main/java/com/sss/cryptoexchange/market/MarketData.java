package com.sss.cryptoexchange.market;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.sss.cryptoexchange.economy.MarketAsset;
import org.slf4j.Logger;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import java.util.function.Consumer;

import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

public final class MarketData implements AutoCloseable {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String BINANCE = "https://data-api.binance.vision/api/v3/";
    private static final String BINANCE_PUBLIC = "https://api.binance.com/api/v3/";
    private static final String FUTURES = "https://fapi.binance.com/fapi/";
    private static final String COINGECKO = "https://api.coingecko.com/api/v3/coins/markets?vs_currency=usd&ids=";
    private static final Set<String> INTERVALS = Set.of("1m", "5m", "15m", "30m", "1h", "4h", "1d", "1w", "1M");
    private static final Duration FRESHNESS = Duration.ofSeconds(5);
    private static final Map<String, MarketAsset> SYMBOLS = Arrays.stream(MarketAsset.values())
            .collect(Collectors.toUnmodifiableMap(MarketAsset::binanceSpotSymbol, asset -> asset));
    private static final Map<String, MarketAsset> GECKO_IDS = Arrays.stream(MarketAsset.values())
            .collect(Collectors.toUnmodifiableMap(MarketAsset::coinGeckoId, asset -> asset));
    private static final Map<String, MarketAsset> FUTURES_SYMBOLS = Arrays.stream(MarketAsset.values())
            .collect(Collectors.toUnmodifiableMap(MarketAsset::binanceFuturesSymbol, asset -> asset));

    public enum PairStatus { UNKNOWN, TRADING, PAUSED, DELISTED }
    public enum Health { WAITING, LIVE, RETRYING, RATE_LIMIT, API_ERROR, OFFLINE, STATIC, FROZEN }
    public record Settings(int quoteMillis, int staleMillis, int supplySeconds, int candleCount) {}

    public record Quote(BigDecimal price, BigDecimal changePercent, BigDecimal high, BigDecimal low,
                        BigDecimal volume, Instant tradeTime, Long lastId, Instant verifiedAt) {
        public Quote(BigDecimal price, BigDecimal changePercent, BigDecimal high, BigDecimal low,
                     BigDecimal volume, Instant time) {
            this(price, changePercent, high, low, volume, time, null, null);
        }

        public Instant time() { return verifiedAt == null ? tradeTime : verifiedAt; }

        Quote withoutProof() {
            return verifiedAt == null ? this :
                    new Quote(price, changePercent, high, low, volume, tradeTime, lastId, null);
        }

        Quote withProof(Instant time) {
            return new Quote(price, changePercent, high, low, volume, tradeTime, lastId, time);
        }
    }
    public record Supply(BigDecimal circulating, BigDecimal marketCap) {}
    public record FuturesQuote(BigDecimal price, BigDecimal markPrice, Instant time) {}
    // Last-trade time is monotonic market evidence. A separately checked origin
    // snapshot can confirm an unchanged official latest price without inventing a trade.
    record TimedPrice(BigDecimal value, Instant tradeTime, Instant verifiedAt) {
        TimedPrice(BigDecimal value, Instant time) { this(value, time, null); }
        Instant time() { return verifiedAt == null ? tradeTime : verifiedAt; }
        TimedPrice withProof(Instant proof) { return new TimedPrice(value, tradeTime, proof); }
    }
    private record MarketSnapshot(String body, Instant confirmedAt) {}
    private record MarketResponse(String body, java.net.http.HttpHeaders headers) {}
    private static final int MAX_MARKET_BODY = 8 * 1024 * 1024;
    public record Candle(long opened, BigDecimal open, BigDecimal high, BigDecimal low, BigDecimal close,
                         BigDecimal volume, long closed) {}
    private record CandlePage(MarketAsset asset, String interval, long before, boolean futures) {}
    private record CachedCandles(Instant expires, List<Candle> values) {}
    private record PairSnapshot(Instant received, Map<MarketAsset, PairStatus> pairs) {}

    private record OfflineMarket(Map<MarketAsset,BigDecimal> prices, Map<MarketAsset,Supply> supplies){
        static final OfflineMarket SNAPSHOT=load();
        private static OfflineMarket load(){
            try(var source=MarketData.class.getResourceAsStream("/data/crypto_economy/offline_market.json")){
                if(source==null)throw new IOException("Missing offline market snapshot");
                var json=JsonParser.parseReader(new java.io.InputStreamReader(source,StandardCharsets.UTF_8)).getAsJsonObject();
                var prices=new EnumMap<MarketAsset,BigDecimal>(MarketAsset.class);
                var supplied=parseSupplies(json.getAsJsonArray("supply").toString());
                var supplies=new EnumMap<MarketAsset,Supply>(MarketAsset.class);
                for(var asset:MarketAsset.values()){
                    var price=json.getAsJsonObject("spot").get(asset.name()).getAsBigDecimal();
                    var supply=supplied.get(asset);
                    if(price.signum()<=0||supply==null||supply.circulating().signum()<=0)throw new IOException("Invalid baseline: "+asset);
                    prices.put(asset,price);
                    supplies.put(asset,new Supply(supply.circulating(),supply.circulating().multiply(price)));
                }
                return new OfflineMarket(Map.copyOf(prices),Map.copyOf(supplies));
            }catch(IOException|RuntimeException invalid){throw new IllegalStateException("Cannot read offline market snapshot",invalid);}
        }
    }

    private final java.util.function.BooleanSupplier liveSetting;
    private final Object modeLock=new Object();
    private final Set<CompletableFuture<?>> pendingHttp=new java.util.HashSet<>();
    private boolean lastMode;
    private long modeGeneration;
    private final SpotRoute spotRoute = new SpotRoute();
    private volatile Instant liveSince=Instant.EPOCH;
    private volatile int liveSpotConfirmations;
    private final Path supplyFile;
    private final Path lastSpotFile;
    private volatile Map<MarketAsset,BigDecimal> lastSpotPrices=Map.of();
    private Map<MarketAsset,BigDecimal> savedSpotPrices=Map.of();
    private volatile Map<MarketAsset,Quote> observedSpotForDisplay=Map.of();
    private final Settings settings;
    private final Duration quoteFreshness;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private final ScheduledThreadPoolExecutor worker = new ScheduledThreadPoolExecutor(5, job -> {
        Thread thread = new Thread(job, "Crypto Exchange markets");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean closed = new AtomicBoolean();
    // Chart requests are deliberately low priority and globally limited for this world.
    private final Semaphore candleRequest = new Semaphore(1);
    private final Map<CandlePage, CompletableFuture<List<Candle>>> candleInFlight = new java.util.HashMap<>();
    private final Map<CandlePage, CachedCandles> candles = new java.util.LinkedHashMap<>(32, 0.75f, true);
    private volatile Map<MarketAsset, Quote> quotes = Map.of();
    // Latest observation per pair in this live-mode generation. Missing pairs remain
    // unavailable, but a delayed response cannot rewind them when they reappear.
    private final Map<MarketAsset, Quote> latestSpotSeen = new EnumMap<>(MarketAsset.class);
    private final SpotProofCache spotProofs = new SpotProofCache();
    private volatile Map<MarketAsset, Quote> futuresStats = Map.of();
    private volatile Map<MarketAsset, Supply> supplies = Map.of();
    private volatile PairSnapshot pairs = new PairSnapshot(Instant.EPOCH, Map.of());
    private volatile PairSnapshot futuresPairs = new PairSnapshot(Instant.EPOCH, Map.of());
    private volatile Map<MarketAsset, TimedPrice> futuresLast = Map.of();
    private volatile Map<MarketAsset, TimedPrice> futuresMarks = Map.of();
    private volatile Instant candlesAllowed = Instant.EPOCH;
    private volatile Instant binanceAllowed = Instant.EPOCH;
    private volatile Instant futuresAllowed = Instant.EPOCH;
    private volatile Consumer<Set<MarketAsset>> quoteListener = assets -> {};
    private volatile Consumer<Set<MarketAsset>> futuresListener = assets -> {};
    private int quoteFailures;
    private int supplyFailures;
    private int futuresFailures;
    private int markFailures;
    private Instant nextSpotMetadata = Instant.EPOCH, nextFuturesMetadata = Instant.EPOCH;
    private Instant nextSpotDiagnostic = Instant.EPOCH, nextLastDiagnostic = Instant.EPOCH, nextMarkDiagnostic = Instant.EPOCH;
    private volatile Health spotHealth = Health.WAITING, futuresHealth = Health.WAITING, markHealth = Health.WAITING, supplyHealth = Health.WAITING;

    public boolean liveCryptoEnabled(){
        synchronized(modeLock){
            boolean enabled=!closed.get()&&liveSetting.getAsBoolean();
            if(enabled!=lastMode){
                lastMode=enabled;
                modeGeneration++;
                spotRoute.reset(modeGeneration);
                liveSince=Instant.now();
                quotes=Map.of();
                latestSpotSeen.clear();
                liveSpotConfirmations=0;
                futuresLast=Map.of();
                futuresMarks=Map.of();
                futuresStats=Map.of();
                var obsolete=List.copyOf(pendingHttp);
                pendingHttp.clear();
                obsolete.forEach(future->future.cancel(true));
            }
            return enabled;
        }
    }

    public boolean fixedPriceMode(){
        synchronized(modeLock){
            return !liveCryptoEnabled() || fixedPriceModeLocked(Instant.now());
        }
    }

    /** Caller holds modeLock; no feed or listener may enter this method with partially published quotes. */
    private boolean fixedPriceModeLocked(Instant now) {
        boolean fresh = hasUsableSpot(quotes, now);
        if (!fresh) liveSpotConfirmations = 0;
        return !fresh || liveSpotConfirmations < 2;
    }

    private boolean hasUsableSpot(Map<MarketAsset, Quote> observed, Instant now) {
        var snapshot = pairs;
        return observed.entrySet().stream().anyMatch(entry ->
                trading(snapshot, entry.getKey(), now) && freshSpot(entry.getValue(), now));
    }

    private static boolean trading(PairSnapshot snapshot, MarketAsset asset, Instant now) {
        return !snapshot.received().isBefore(now.minusSeconds(300))
                && snapshot.pairs().get(asset) == PairStatus.TRADING;
    }

    private boolean freshSpot(Quote quote, Instant now) {
        return quote != null && !quote.time().isBefore(liveSince) && within(quote.time(), now, quoteFreshness);
    }

    public Health spotHealth() { return fixedPriceMode()?(liveCryptoEnabled()?Health.FROZEN:Health.STATIC):Instant.now().isBefore(binanceAllowed) ? Health.RATE_LIMIT : spotHealth; }
    public Health futuresHealth() {
        if(fixedPriceMode())return Health.OFFLINE;
        if (Instant.now().isBefore(futuresAllowed)) return Health.RATE_LIMIT;
        return markHealth == Health.LIVE ? futuresHealth : markHealth;
    }
    public Health supplyHealth() { return fixedPriceMode()?Health.OFFLINE:supplyHealth; }
    public boolean hasFreshQuotes(boolean futures, Instant now) {
        if(fixedPriceMode())return !closed.get()&&!futures&&!OfflineMarket.SNAPSHOT.prices().isEmpty();
        return futures ? futuresLast.keySet().stream().anyMatch(asset -> futuresQuote(asset, now) != null)
                : quotes.keySet().stream().anyMatch(asset -> quote(asset, now) != null);
    }

    public boolean hasAnyFreshBinanceData(Instant now) {
        if(!liveCryptoEnabled())return false;
        return !fixedPriceMode() || futuresMarks.keySet().stream().anyMatch(asset -> futuresMark(asset, now) != null)
                || futuresLast.keySet().stream().anyMatch(asset -> futuresLast(asset, now) != null);
    }

    public String candleState(Throwable error, boolean futures) {
        while (error instanceof java.util.concurrent.CompletionException && error.getCause() != null) error = error.getCause();
        if (error == null) return "LIVE";
        if (error instanceof IllegalArgumentException && "Market or interval unavailable".equals(error.getMessage())) return "PAIR";
        if (error instanceof IllegalStateException && "Candle retrieval is busy".equals(error.getMessage())) {
            return Instant.now().isBefore(futures ? futuresAllowed : binanceAllowed) ? "RATE_LIMIT" : "WAITING";
        }
        return error instanceof Exception cause ? health(cause, false).name() : "API_ERROR";
    }

    public MarketData(Path supplyFile) {
        this(supplyFile, new Settings(1000, 10000, 3600, 300));
    }

    public MarketData(Path supplyFile, Settings settings) {
        this(supplyFile,settings,()->true);
    }

    public MarketData(Path supplyFile,Settings settings,java.util.function.BooleanSupplier liveSetting){
        this(supplyFile,settings,liveSetting,true);
    }

    MarketData(Path supplyFile,Settings settings,java.util.function.BooleanSupplier liveSetting,boolean startFeeds){
        this.liveSetting=java.util.Objects.requireNonNull(liveSetting);
        this.lastMode=liveSetting.getAsBoolean();
        this.supplyFile = supplyFile;
        this.lastSpotFile=supplyFile.resolveSibling(com.sss.cryptoeconomy.WorldDataPaths.LAST_SPOT);
        readLastSpot();
        this.settings = settings;
        this.quoteFreshness = Duration.ofMillis(settings.staleMillis());
        worker.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
        if(!startFeeds)return;
        worker.execute(this::refreshQuotes);
        worker.execute(() -> refreshFutures(true));
        worker.execute(() -> refreshFutures(false));
        worker.schedule(this::refreshFuturesStats, 4, TimeUnit.SECONDS);
        worker.execute(() -> {
            try {
                if (Files.isRegularFile(supplyFile)) {
                    supplies = Map.copyOf(parseSupplies(Files.readString(supplyFile)));
                }
            } catch (IOException | RuntimeException error) {
                LOG.warn("Cannot load cached CoinGecko supply", error);
            }
            refreshSupply();
        });
    }

    public Quote quote(MarketAsset asset, Instant now) {
        if(closed.get())return null;
        if(fixedPriceMode()){
            var base=OfflineMarket.SNAPSHOT.prices();
            BigDecimal price=liveCryptoEnabled()?lastSpotPrices.getOrDefault(asset,base.get(asset)):base.get(asset);
            return price==null?null:new Quote(price,BigDecimal.ZERO,price,price,BigDecimal.ZERO,now);
        }
        Quote quote = quotes.get(asset);
        return status(asset, now) == PairStatus.TRADING && quote != null && !quote.time().isBefore(liveSince) && within(quote.time(), now, quoteFreshness)
                ? quote : null;
    }

    public record LastSpotDisplay(BigDecimal price, Long ageMillis) {}

    /** Informational only: neither the cache nor its age can authorize an order. */
    public LastSpotDisplay lastSpotDisplay(MarketAsset asset, Instant now) {
        if (closed.get() || fixedPriceMode() || status(asset, now) != PairStatus.TRADING) return null;
        var observed = observedSpotForDisplay.get(asset);
        if (observed != null && !observed.time().isAfter(now.plus(FRESHNESS))) {
            return new LastSpotDisplay(observed.price(), Math.max(0, Duration.between(observed.time(), now).toMillis()));
        }
        var saved = lastSpotPrices.get(asset);
        return saved == null ? null : new LastSpotDisplay(saved, null);
    }

    /** Display-only, generation-local futures observation; never used for trading or PNL. */
    public LastSpotDisplay lastFuturesDisplay(MarketAsset asset, Instant now) {
        if (closed.get() || fixedPriceMode() || status(asset, now, true) != PairStatus.TRADING) return null;
        TimedPrice observed = futuresLast.get(asset);
        if (observed == null || observed.value().signum() <= 0 || observed.time().isBefore(liveSince)
                || observed.time().isAfter(now.plus(FRESHNESS))) return null;
        return new LastSpotDisplay(observed.value(), Math.max(0, Duration.between(observed.time(), now).toMillis()));
    }

    /** A disconnect is display-only, never an alternate execution price. */
    public Quote tradeQuote(MarketAsset asset,Instant now){
        synchronized (modeLock) {
            if (closed.get()) return null;
            if (!liveCryptoEnabled()) {
                BigDecimal fixed = OfflineMarket.SNAPSHOT.prices().get(asset);
                return fixed == null ? null : new Quote(fixed, BigDecimal.ZERO, fixed, fixed, BigDecimal.ZERO, now);
            }
            return liveTradeQuoteLocked(asset, now);
        }
    }

    /** Pending orders require an actual live quote even during a simultaneous config change. */
    public Quote liveTradeQuote(MarketAsset asset, Instant now) {
        synchronized (modeLock) {
            return liveCryptoEnabled() ? liveTradeQuoteLocked(asset, now) : null;
        }
    }

    private Quote liveTradeQuoteLocked(MarketAsset asset, Instant now) {
        if (fixedPriceModeLocked(now)) return null;
        var live = quotes.get(asset);
        return trading(pairs, asset, now) && freshSpot(live, now) ? live : null;
    }

    public PairStatus status(MarketAsset asset, Instant now) {
        return status(asset, now, false);
    }

    public PairStatus status(MarketAsset asset, Instant now, boolean futures) {
        if(fixedPriceMode())return !closed.get()&&!futures&&OfflineMarket.SNAPSHOT.prices().containsKey(asset)?PairStatus.TRADING:PairStatus.PAUSED;
        PairSnapshot snapshot = futures ? futuresPairs : pairs;
        if (snapshot.received().isBefore(now.minusSeconds(300))) {
            return PairStatus.UNKNOWN;
        }
        return snapshot.pairs().getOrDefault(asset, PairStatus.UNKNOWN);
    }

    public FuturesQuote futuresQuote(MarketAsset asset, Instant now) {
        TimedPrice last = futuresLast.get(asset);
        TimedPrice mark = futuresMarks.get(asset);
        return isFuturesPriceUsable(asset, now, last) && isFuturesPriceUsable(asset, now, mark)
                ? combine(last, mark) : null;
    }

    public BigDecimal futuresMark(MarketAsset asset, Instant now) {
        var mark = futuresMarks.get(asset);
        return isFuturesPriceUsable(asset, now, mark) ? mark.value() : null;
    }

    public BigDecimal futuresLast(MarketAsset asset, Instant now) {
        var last = futuresLast.get(asset);
        return isFuturesPriceUsable(asset, now, last) ? last.value() : null;
    }

    private boolean isFuturesPriceUsable(MarketAsset asset, Instant now, TimedPrice price) {
        return !closed.get() && status(asset, now, true) == PairStatus.TRADING && price != null
                && !price.time().isBefore(liveSince) && within(price.time(), now, quoteFreshness);
    }

    static boolean fresh(Instant timestamp, Instant now) {
        return within(timestamp, now, FRESHNESS);
    }

    private static boolean within(Instant timestamp, Instant now, Duration freshness) {
        return !timestamp.isBefore(now.minus(freshness)) && !timestamp.isAfter(now.plus(FRESHNESS));
    }

    public Supply supply(MarketAsset asset) {
        if(!fixedPriceMode())return supplies.get(asset);
        if(closed.get())return null;
        return liveCryptoEnabled()?supplies.getOrDefault(asset,OfflineMarket.SNAPSHOT.supplies().get(asset))
                :OfflineMarket.SNAPSHOT.supplies().get(asset);
    }

    public void onQuotes(Consumer<Set<MarketAsset>> listener) {
        quoteListener = listener;
    }

    public void onFuturesQuotes(Consumer<Set<MarketAsset>> listener) {
        futuresListener = listener;
        if (!futuresMarks.isEmpty()) {
            listener.accept(futuresMarks.keySet());
        }
    }

    private void refreshQuotes() {
        long delay = settings.quoteMillis();
        long generation = -1;
        try {
            Instant now = Instant.now();
            synchronized (modeLock) {
                if (!liveCryptoEnabled()) { delay = 1000; return; }
                generation = modeGeneration;
                // Detect an outage before fresh metadata or ticker data can hide it.
                fixedPriceModeLocked(now);
            }
            if (now.isBefore(binanceAllowed)) {
                delay = Math.max(1000, Duration.between(now, binanceAllowed).toMillis());
                return;
            }
            pairs = refreshPairs(pairs, BINANCE + "exchangeInfo", false, now);
            String symbols = pairs.pairs().entrySet().stream().filter(pair -> pair.getValue() == PairStatus.TRADING)
                    .map(pair -> "\"" + pair.getKey().binanceSpotSymbol() + "\"")
                    .sorted().collect(Collectors.joining(",", "[", "]"));
            var next = symbols.equals("[]") ? Map.<MarketAsset, Quote>of()
                    : parseQuotes(fetch(BINANCE + "ticker/24hr?symbols=" + encode(symbols)));
            spotProofs.begin(generation);
            Instant receivedAt = Instant.now();
            var needed = spotProofs.needed(next, receivedAt, quoteFreshness);
            if (!needed.isEmpty()) {
                try {
                    var verified = parseQuotes(fetch(rollingSpotUrl(needed)));
                    spotProofs.update(next, needed, verified, Instant.now(), quoteFreshness);
                } catch (IOException | RuntimeException error) {
                    // A failed optional check never discards freshly received primary quotes.
                    spotProofs.discard(needed);
                    if (error instanceof RateLimit limit) deferBinance(false, limit);
                    LOG.debug("Binance spot rolling verification failed: {}", describeFailure(error));
                }
            }
            Set<MarketAsset> contradicted = spotProofs.contradicted(next);
            next = spotProofs.attach(next, Instant.now(), quoteFreshness);
            if (now.isAfter(nextSpotDiagnostic) && reportStale("Spot", next, Quote::time)) {
                nextSpotDiagnostic = now.plusSeconds(30);
            }
            if (!acceptSpotQuotes(next, Instant.now(), generation, contradicted)) return;
            quoteFailures = 0;
            spotHealth = Health.LIVE;
        } catch (IOException | RuntimeException error) {
            // Already published quotes retain their original provider timestamp and
            // age out normally. Never carry proof into the next primary response.
            spotProofs.clear();
            spotHealth = health(error, quotes.values().stream().anyMatch(quote -> within(quote.time(), Instant.now(), quoteFreshness)));
            delay = retry(++quoteFailures, 60, error) * 1000L;
            if (error instanceof RateLimit limit) {
                deferBinance(false, limit);
            }
            if (quoteFailures == 1 || quoteFailures % 8 == 0) {
                LOG.warn("Binance Spot update failed: {}", describeFailure(error));
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return;
        } finally {
            schedule(this::refreshQuotes, delay);
        }
    }

    static String rollingSpotUrl(List<MarketAsset> assets) {
        String symbols = assets.stream().map(MarketAsset::binanceSpotSymbol).sorted()
                .map(symbol -> "\"" + symbol + "\"").collect(Collectors.joining(",", "[", "]"));
        return BINANCE + "ticker?windowSize=1d&symbols=" + encode(symbols);
    }

    static boolean sameSpotTrade(Quote primary, Quote other) {
        return primary != null && other != null && primary.lastId() != null
                && primary.lastId() >= 0 && primary.lastId().equals(other.lastId())
                && primary.price().compareTo(other.price()) == 0;
    }

    /**
     * Only affirmative, matching provider observations can attest a quiet pair. The
     * proof time is Binance's rolling-window end, never our own receipt time.
     * This cache belongs to the single spot polling worker, not to chart/futures threads.
     */
    static final class SpotProofCache {
        private final Map<MarketAsset, Quote> proof = new EnumMap<>(MarketAsset.class);
        // A newer or same-ID contradictory affirmative observation is not a
        // connection outage. Do not re-attest the lagging primary until it catches up.
        private final Map<MarketAsset, Quote> contradictions = new EnumMap<>(MarketAsset.class);
        private long generation = Long.MIN_VALUE;
        private Instant nextRequest = Instant.EPOCH;

        void begin(long generation) {
            if (this.generation != generation) {
                proof.clear();
                contradictions.clear();
                this.generation = generation;
            }
        }

        void clear() { proof.clear(); }

        void discard(List<MarketAsset> assets) { assets.forEach(proof::remove); }

        private static boolean validProof(Quote primary, Quote candidate, Instant now, Duration freshness) {
            return sameSpotTrade(primary, candidate)
                    && !candidate.tradeTime().isBefore(primary.tradeTime())
                    && !primary.tradeTime().isAfter(now.plus(FRESHNESS))
                    && within(candidate.tradeTime(), now, freshness);
        }

        Set<MarketAsset> contradicted(Map<MarketAsset, Quote> primary) {
            contradictions.entrySet().removeIf(entry -> {
                var current = primary.get(entry.getKey());
                var contradiction = entry.getValue();
                return current != null && current.lastId() != null &&
                        (current.lastId() > contradiction.lastId()
                        || (current.lastId().equals(contradiction.lastId())
                            && current.price().compareTo(contradiction.price()) == 0));
            });
            return Set.copyOf(contradictions.keySet());
        }

        private static boolean explicitContradiction(Quote primary, Quote candidate, Instant now, Duration freshness) {
            return primary != null && candidate != null && primary.lastId() != null && primary.lastId() >= 0
                    && candidate.lastId() != null && candidate.lastId() >= primary.lastId()
                    && !candidate.tradeTime().isBefore(primary.tradeTime())
                    && within(candidate.tradeTime(), now, freshness)
                    && !sameSpotTrade(primary, candidate);
        }

        List<MarketAsset> needed(Map<MarketAsset, Quote> primary, Instant now, Duration freshness) {
            contradicted(primary);
            proof.entrySet().removeIf(entry -> !validProof(primary.get(entry.getKey()), entry.getValue(), now, freshness));
            if (now.isBefore(nextRequest)) return List.of();
            Duration refreshAge = freshness.compareTo(Duration.ofSeconds(5)) > 0
                    ? freshness.minusSeconds(5) : freshness.dividedBy(2);
            var result = primary.entrySet().stream()
                    .filter(entry -> entry.getValue().lastId() != null && entry.getValue().lastId() >= 0)
                    .filter(entry -> !entry.getValue().tradeTime().isAfter(now.plus(FRESHNESS)))
                    .filter(entry -> {
                        Instant effective = entry.getValue().tradeTime();
                        var cached = proof.get(entry.getKey());
                        if (cached != null && cached.tradeTime().isAfter(effective)) effective = cached.tradeTime();
                        return !effective.isAfter(now.minus(refreshAge));
                    })
                    .map(Map.Entry::getKey).sorted().toList();
            if (!result.isEmpty()) nextRequest = now.plusSeconds(3);
            return result;
        }

        void update(Map<MarketAsset, Quote> primary, List<MarketAsset> requested,
                    Map<MarketAsset, Quote> returned, Instant now, Duration freshness) {
            for (var asset : requested) {
                var candidate = returned.get(asset);
                if (explicitContradiction(primary.get(asset), candidate, now, freshness)) {
                    var old = contradictions.get(asset);
                    if (old == null || candidate.lastId() >= old.lastId()) contradictions.put(asset, candidate);
                }
                if (contradictions.containsKey(asset) || !validProof(primary.get(asset), candidate, now, freshness)) {
                    proof.remove(asset);
                    continue;
                }
                var old = proof.get(asset);
                if (old == null || candidate.tradeTime().isAfter(old.tradeTime())) proof.put(asset, candidate);
            }
        }

        Map<MarketAsset, Quote> attach(Map<MarketAsset, Quote> primary, Instant now, Duration freshness) {
            var result = new EnumMap<MarketAsset, Quote>(MarketAsset.class);
            primary.forEach((asset, quote) -> {
                var candidate = proof.get(asset);
                result.put(asset, !contradictions.containsKey(asset) && validProof(quote, candidate, now, freshness)
                        && candidate.tradeTime().isAfter(quote.tradeTime())
                        ? quote.withProof(candidate.tradeTime()) : quote);
            });
            return Map.copyOf(result);
        }
    }

    private PairSnapshot refreshPairs(PairSnapshot current, String endpoint, boolean futures, Instant now)
            throws IOException, InterruptedException {
        if (now.isBefore(futures ? nextFuturesMetadata : nextSpotMetadata)) return current;
        try {
            var pairs = futures ? parsePairs(fetch(endpoint), true) : fetchSpotMetadata(this::fetch);
            Instant received = Instant.now();
            if (futures) nextFuturesMetadata = received.plusSeconds(120);
            else nextSpotMetadata = received.plusSeconds(120);
            return new PairSnapshot(received, pairs);
        } catch (IOException | RuntimeException error) {
            if (error instanceof RateLimit || current.pairs().isEmpty()) throw error;
            if (futures) nextFuturesMetadata = now.plusSeconds(12);
            else nextSpotMetadata = now.plusSeconds(12);
            LOG.debug("Binance {} exchange information refresh failed: {}", futures ? "Futures" : "Spot", error.toString());
            return current;
        }
    }

    @FunctionalInterface
    interface MetadataFetcher {
        String fetch(String url) throws IOException, InterruptedException;
    }

    static String spotMetadataUrl(List<String> symbols) {
        String json = symbols.stream().map(symbol -> "\"" + symbol + "\"")
                .collect(Collectors.joining(",", "[", "]"));
        return BINANCE + "exchangeInfo?symbols=" + encode(json) + "&showPermissionSets=false";
    }

    static Map<MarketAsset, PairStatus> fetchSpotMetadata(MetadataFetcher fetcher)
            throws IOException, InterruptedException {
        var result = new EnumMap<MarketAsset, PairStatus>(MarketAsset.class);
        loadSpotMetadata(SYMBOLS.keySet().stream().sorted().toList(), fetcher, result);
        return Map.copyOf(result);
    }

    private static void loadSpotMetadata(List<String> requested, MetadataFetcher fetcher,
                                         Map<MarketAsset, PairStatus> result)
            throws IOException, InterruptedException {
        Map<MarketAsset, PairStatus> parsed;
        try {
            parsed = parsePairs(fetcher.fetch(spotMetadataUrl(requested)), false);
        } catch (ProviderError error) {
            // A delisted symbol invalidates an entire Binance symbols query. Isolate
            // that symbol without downloading the whole exchange or hiding other pairs.
            if (!error.invalidSymbol()) throw error;
            if (requested.size() == 1) {
                result.put(SYMBOLS.get(requested.get(0)), PairStatus.DELISTED);
                return;
            }
            int midpoint = requested.size() / 2;
            loadSpotMetadata(requested.subList(0, midpoint), fetcher, result);
            loadSpotMetadata(requested.subList(midpoint, requested.size()), fetcher, result);
            return;
        }
        for (String symbol : requested) {
            MarketAsset asset = SYMBOLS.get(symbol);
            PairStatus status = parsed.get(asset);
            if (status == PairStatus.DELISTED) {
                // Do not treat an incomplete filtered response as proof of delisting.
                if (requested.size() == 1) throw new IOException("Incomplete Binance metadata for " + symbol);
                loadSpotMetadata(List.of(symbol), fetcher, result);
            } else {
                result.put(asset, status);
            }
        }
    }

    private static Health health(Exception error, boolean hasUsableQuotes) {
        if (error instanceof RateLimit) return Health.RATE_LIMIT;
        if (error instanceof java.net.http.HttpTimeoutException) return Health.RETRYING;
        if (error instanceof ProviderError || error instanceof RuntimeException) return Health.API_ERROR;
        return hasUsableQuotes ? Health.RETRYING : Health.OFFLINE;
    }

    private void refreshSupply() {
        long delay = settings.supplySeconds();
        try {
            if(!liveCryptoEnabled()){delay=2;return;}
            String ids = GECKO_IDS.keySet().stream().sorted().collect(Collectors.joining(","));
            var next = new EnumMap<MarketAsset, Supply>(MarketAsset.class);
            next.putAll(supplies);
            next.putAll(parseSupplies(fetch(COINGECKO + encode(ids))));
            JsonArray snapshot = new JsonArray();
            next.forEach((asset, supply) -> {
                JsonObject row = new JsonObject();
                row.addProperty("id", asset.coinGeckoId());
                row.addProperty("circulating_supply", supply.circulating());
                row.addProperty("market_cap", supply.marketCap());
                snapshot.add(row);
            });
            Path temporary = supplyFile.resolveSibling(supplyFile.getFileName() + ".tmp");
            Files.writeString(temporary, snapshot.toString());
            Files.move(temporary, supplyFile, ATOMIC_MOVE, REPLACE_EXISTING);
            supplies = Map.copyOf(next);
            supplyFailures = 0;
            supplyHealth = Health.LIVE;
            quoteListener.accept(next.keySet());
        } catch (IOException | RuntimeException error) {
            supplyHealth = Health.RETRYING;
            delay = Math.max(60, retry(++supplyFailures, 3600, error));
            if (supplyFailures == 1) {
                LOG.warn("CoinGecko supply update failed: {}", error.toString());
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return;
        } finally {
            schedule(this::refreshSupply, delay * 1000L);
        }
    }

    private void refreshFutures(boolean mark) {
        long delay = settings.quoteMillis();
        try {
            final long generation;
            Instant now = Instant.now();
            synchronized (modeLock) {
                if (!liveCryptoEnabled()) { delay=1000; return; }
                generation = modeGeneration;
            }
            if (now.isBefore(futuresAllowed)) {
                delay = Math.max(1000, Duration.between(now, futuresAllowed).toMillis());
                return;
            }
            PairSnapshot previousPairs = futuresPairs;
            PairSnapshot fetchedPairs = mark ? refreshPairs(previousPairs, FUTURES + "v1/exchangeInfo", true, now) : previousPairs;
            // Publish successful metadata even if this cycle's mark request fails.
            // Otherwise nextFuturesMetadata could suppress the initial listing for 120s.
            if (mark) {
                synchronized (modeLock) {
                    if (!liveCryptoEnabled() || generation != modeGeneration) return;
                    futuresPairs = fetchedPairs;
                }
            }
            String endpoint = mark ? "v1/premiumIndex" : "v2/ticker/price";
            MarketSnapshot snapshot = fetchMarketSnapshot(FUTURES + endpoint);
            var received = parseFuturesPrices(snapshot.body(), mark ? "markPrice" : "price");
            // The mark event has its own provider timestamp. Never substitute mark,
            // order-book or local receipt price for the actual last transaction.
            Instant checkedAt = Instant.now();
            received = verifiedFuturesSnapshot(received, snapshot.confirmedAt(), checkedAt, mark);
            Set<MarketAsset> changed;
            synchronized (modeLock) {
                // A mode change after the HTTP request completed cannot publish a stale generation.
                if (!liveCryptoEnabled() || generation != modeGeneration) return;
                var previous = mark ? futuresMarks : futuresLast;
                int failures = mark ? markFailures : futuresFailures;
                var latest = newestFutures(previous, received, checkedAt);
                if (now.isAfter(mark ? nextMarkDiagnostic : nextLastDiagnostic)
                        && reportStale(mark ? "Mark Price" : "Futures Last", latest, TimedPrice::time)) {
                    if (mark) nextMarkDiagnostic = now.plusSeconds(30);
                    else nextLastDiagnostic = now.plusSeconds(30);
                }
                changed = changedFutures(previous, latest, checkedAt, futuresPairs != previousPairs || failures > 0);
                if (mark) {
                    futuresMarks = latest;
                    markFailures = 0;
                    markHealth = Health.LIVE;
                } else {
                    futuresLast = latest;
                    futuresFailures = 0;
                    futuresHealth = Health.LIVE;
                }
            }
            if (!changed.isEmpty()) futuresListener.accept(changed);
        } catch (IOException | RuntimeException error) {
            var prices = mark ? futuresMarks : futuresLast;
            Health next = health(error, prices.values().stream().anyMatch(price -> within(price.time(), Instant.now(), quoteFreshness)));
            int failures;
            if (mark) {
                markHealth = next;
                failures = ++markFailures;
            } else {
                futuresHealth = next;
                failures = ++futuresFailures;
            }
            delay = retry(failures, 60, error) * 1000L;
            if (error instanceof RateLimit limit) deferBinance(true, limit);
            if (failures == 1 || failures % 8 == 0) {
                LOG.warn("Binance {} update failed: {}", mark ? "Mark Price" : "Futures Last Price", describeFailure(error));
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return;
        } finally {
            schedule(() -> refreshFutures(mark), delay);
        }
    }

    private <T> boolean reportStale(String feed, Map<MarketAsset, T> data, java.util.function.Function<T, Instant> time) {
        if (!LOG.isDebugEnabled()) return false;
        Instant now = Instant.now();
        var stale = new java.util.StringJoiner(", ");
        data.forEach((asset, row) -> {
            Duration age = Duration.between(time.apply(row), now);
            if (age.compareTo(quoteFreshness) > 0) stale.add(asset.name() + "=" + age.toMillis() + "ms");
        });
        if (stale.length() == 0) return false;
        LOG.debug("Binance {} returned stale market data: {}", feed, stale);
        return true;
    }

    private synchronized void deferBinance(boolean futures, RateLimit limit) {
        Instant until = Instant.now().plusSeconds(limit.retryAfter);
        if (futures) {
            if (until.isAfter(futuresAllowed)) futuresAllowed = until;
        } else if (until.isAfter(binanceAllowed)) binanceAllowed = until;
    }

    public Quote futuresStats(MarketAsset asset) { return fixedPriceMode()?null:futuresStats.get(asset); }

    private void refreshFuturesStats() {
        long delay = 30_000;
        try {
            if(!liveCryptoEnabled()){delay=1000;return;}
            if (Instant.now().isBefore(futuresAllowed)) return;
            futuresStats = parseTickers(fetch(FUTURES + "v1/ticker/24hr"), FUTURES_SYMBOLS, true);
        } catch (IOException | RuntimeException error) {
            if (error instanceof RateLimit limit) deferBinance(true, limit);
            LOG.debug("Binance futures 24h statistics request failed: {}", error.toString());
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } finally {
            schedule(this::refreshFuturesStats, delay);
        }
    }

    public CompletableFuture<List<Candle>> candles(MarketAsset asset, String interval, long before) {
        return candles(asset, interval, before, false);
    }

    public CompletableFuture<List<Candle>> candles(MarketAsset asset, String interval, long before, boolean futures) {
        if(fixedPriceMode())return CompletableFuture.completedFuture(List.of());
        if (!INTERVALS.contains(interval) || before < 0 || status(asset, Instant.now(), futures) != PairStatus.TRADING) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Market or interval unavailable"));
        }
        CandlePage page = new CandlePage(asset, interval, before, futures);
        Instant now = Instant.now();
        synchronized (candles) {
            CachedCandles cached = candles.get(page);
            if (cached != null && now.isBefore(cached.expires())) return CompletableFuture.completedFuture(cached.values());
            var pending = candleInFlight.get(page);
            if (pending != null) return pending;
            if (closed.get() || now.isBefore(futures ? futuresAllowed : binanceAllowed) || now.isBefore(candlesAllowed)
                    || !candleRequest.tryAcquire()) {
                return CompletableFuture.failedFuture(new IllegalStateException("Candle retrieval is busy"));
            }
            candlesAllowed = now.plusSeconds(1);
            return scheduleCandle(page);
        }
    }

    private CompletableFuture<List<Candle>> scheduleCandle(CandlePage page) {
        MarketAsset asset = page.asset();
        String interval = page.interval();
        boolean futures = page.futures();
        long before = page.before();
        try {
            var request = CompletableFuture.supplyAsync(() -> {
                try {
                    String end = before == 0 ? "" : "&endTime=" + (before - 1);
                    String endpoint = futures ? FUTURES + "v1/klines" : BINANCE + "klines";
                    String symbol = futures ? asset.binanceFuturesSymbol() : asset.binanceSpotSymbol();
                    var values = parseCandles(fetch(endpoint + "?symbol=" + symbol
                            + "&interval=" + interval + "&limit=" + settings.candleCount() + end),
                            futures ? asset.contractMultiplier() : 1);
                    synchronized (candles) {
                        candles.put(page, new CachedCandles(Instant.now().plusSeconds(before == 0 ? 15 : 3600), values));
                        if (candles.size() > 64) {
                            candles.remove(candles.keySet().iterator().next());
                        }
                    }
                    return values;
                } catch (IOException | RuntimeException | InterruptedException error) {
                    if (error instanceof RateLimit limit) {
                        deferBinance(futures, limit);
                    }
                    if (error instanceof InterruptedException) {
                        Thread.currentThread().interrupt();
                    } else {
                        LOG.debug("Binance candle request failed for {} {} (futures={}): {}", asset, interval, futures, error.toString());
                    }
                    throw new java.util.concurrent.CompletionException(error);
                } finally {
                    candleRequest.release();
                }
            }, worker);
            candleInFlight.put(page, request);
            request.whenComplete((value, error) -> {
                synchronized (candles) { candleInFlight.remove(page, request); }
            });
            return request;
        } catch (java.util.concurrent.RejectedExecutionException stopped) {
            candleRequest.release();
            return CompletableFuture.failedFuture(stopped);
        }
    }

    private void readLastSpot(){
        if(!Files.isRegularFile(lastSpotFile))return;
        try{
            var json=JsonParser.parseString(Files.readString(lastSpotFile)).getAsJsonObject();
            var restored=new EnumMap<MarketAsset,BigDecimal>(MarketAsset.class);
            for(var asset:MarketAsset.values()){
                var field=json.get(asset.name());
                if(field==null)continue;
                BigDecimal value=field.getAsBigDecimal();
                if(value.signum()>0&&value.precision()<=40&&Math.abs((long)value.scale())<=24)restored.put(asset,value);
            }
            lastSpotPrices=savedSpotPrices=Map.copyOf(restored);
        }catch(IOException|RuntimeException invalid){LOG.warn("Cannot load last live spot prices",invalid);}
    }

    void acceptSpotQuotes(Map<MarketAsset, Quote> received, Instant now) {
        acceptSpotQuotes(received, now, Set.of());
    }

    void acceptSpotQuotes(Map<MarketAsset, Quote> received, Instant now, Set<MarketAsset> contradicted) {
        final long generation;
        synchronized (modeLock) {
            if (!liveCryptoEnabled()) return;
            generation = modeGeneration;
        }
        acceptSpotQuotes(received, now, generation, contradicted);
    }

    private boolean acceptSpotQuotes(Map<MarketAsset, Quote> received, Instant now, long generation, Set<MarketAsset> contradicted) {
        Set<MarketAsset> changed = java.util.EnumSet.noneOf(MarketAsset.class);
        Set<MarketAsset> resumedFutures = java.util.EnumSet.noneOf(MarketAsset.class);
        Map<MarketAsset, Quote> accepted;
        synchronized (modeLock) {
            if (!liveCryptoEnabled() || generation != modeGeneration) return false;
            boolean wasFrozen = fixedPriceModeLocked(now);
            var previous = quotes;
            var newest = new EnumMap<MarketAsset, Quote>(MarketAsset.class);
            received.forEach((asset, offered) -> {
                var published = previous.get(asset);
                if (offered.time().isAfter(now.plus(FRESHNESS)) || offered.tradeTime().isAfter(now.plus(FRESHNESS))) return;
                if (offered.time().isBefore(liveSince)) {
                    // The rolling proof may be temporarily unavailable; allow the
                    // identical previously confirmed trade to finish its own grace.
                    if (contradicted.contains(asset) || published == null || !sameSpotTrade(published, offered)
                            || !published.tradeTime().equals(offered.tradeTime())
                            || !freshSpot(published, now) || !trading(pairs, asset, now)) return;
                    newest.put(asset, published);
                    return;
                }
                var old = latestSpotSeen.get(asset);
                // Order by the trade observation, not the rolling attestation. An
                // attestation must never suppress a subsequent actual/new trade.
                boolean olderId = old != null && old.lastId() != null && offered.lastId() != null
                        && offered.lastId() < old.lastId();
                var chosen = old != null && !old.tradeTime().isAfter(now.plus(FRESHNESS))
                        && (olderId || !offered.tradeTime().isAfter(old.tradeTime())) ? old : offered.withoutProof();
                latestSpotSeen.put(asset, chosen.withoutProof());
                if (!contradicted.contains(asset) && offered.verifiedAt() != null && sameSpotTrade(chosen, offered)
                        && !offered.verifiedAt().isBefore(chosen.tradeTime())) {
                    chosen = chosen.withProof(offered.verifiedAt());
                }
                // A matching old trade without a refreshed rolling proof may keep
                // its already published confirmation only until the original expiry.
                if (!contradicted.contains(asset) && published != null && sameSpotTrade(published, offered)
                        && published.tradeTime().equals(offered.tradeTime())
                        && sameSpotTrade(chosen, offered) && freshSpot(published, now)
                        && published.time().isAfter(chosen.time()) && trading(pairs, asset, now)) {
                    chosen = chosen.withProof(published.verifiedAt());
                }
                newest.put(asset, chosen);
            });
            previous.forEach((asset, quote) -> {
                if (!contradicted.contains(asset) && !received.containsKey(asset) && trading(pairs, asset, now) && freshSpot(quote, now)) {
                    newest.putIfAbsent(asset, quote);
                }
            });
            accepted = Map.copyOf(newest);
            quotes = accepted;
            // Do not count previously retained data as a new confirmation after an outage.
            if (!hasUsableSpot(received, now)) {
                // A transient missing/quiet primary does not revoke an unexpired
                // confirmation. It cannot count as recovery or extend its time.
                if (!hasUsableSpot(accepted, now)) liveSpotConfirmations = 0;
            } else {
                // A cached rolling proof must not count twice towards recovery.
                boolean newEvidence = received.entrySet().stream().anyMatch(entry -> {
                    var offered = entry.getValue();
                    if (!trading(pairs, entry.getKey(), now)) return false;
                    if (freshSpot(offered.withoutProof(), now)) return true;
                    if (contradicted.contains(entry.getKey())) return false;
                    var old = previous.get(entry.getKey());
                    return freshSpot(offered, now) && offered.verifiedAt() != null
                            && (old == null || old.verifiedAt() == null || offered.verifiedAt().isAfter(old.verifiedAt()));
                });
                if (newEvidence) liveSpotConfirmations = Math.min(2, liveSpotConfirmations + 1);
            }
            if (!fixedPriceModeLocked(now)) {
                boolean resumed = wasFrozen;
                accepted.forEach((asset, quote) -> {
                    var old = previous.get(asset);
                    if (trading(pairs, asset, now) && freshSpot(quote, now)
                            && (resumed || !freshSpot(old, now) || old.price().compareTo(quote.price()) != 0)) {
                        changed.add(asset);
                    }
                });
                if (resumed) {
                    // Futures updates can have arrived while the shared market gate was
                    // frozen. Replay the currently usable marks/last prices once at recovery.
                    for (MarketAsset asset : MarketAsset.values()) {
                        if (trading(futuresPairs, asset, now)
                                && (freshFuture(futuresMarks.get(asset), now) || freshFuture(futuresLast.get(asset), now))) {
                            resumedFutures.add(asset);
                        }
                    }
                }
            }
        }
        rememberSpot(accepted, now);
        // WorldEconomy calls back into MarketData. Never invoke it while holding modeLock.
        if (!changed.isEmpty()) quoteListener.accept(changed);
        if (!resumedFutures.isEmpty()) futuresListener.accept(resumedFutures);
        return true;
    }

    private boolean freshFuture(TimedPrice price, Instant now) {
        return price != null && !price.time().isBefore(liveSince) && within(price.time(), now, quoteFreshness);
    }

    private synchronized void rememberSpot(Map<MarketAsset,Quote> observed,Instant now){
        var display = new EnumMap<MarketAsset,Quote>(MarketAsset.class);
        display.putAll(observedSpotForDisplay);
        observed.forEach((asset,quote)->{
            if (quote.price().signum() > 0 && !quote.time().isAfter(now.plus(FRESHNESS))) {
                display.merge(asset, quote, (before, after) ->
                        after.tradeTime().isAfter(before.tradeTime())
                                || (sameSpotTrade(before, after) && after.time().isAfter(before.time()))
                                ? after : before);
            }
        });
        observedSpotForDisplay = Map.copyOf(display);
        var updated=new EnumMap<MarketAsset,BigDecimal>(MarketAsset.class);
        updated.putAll(lastSpotPrices);
        observed.forEach((asset,quote)->{
            if(!quote.time().isBefore(liveSince)&&within(quote.time(),now,quoteFreshness))updated.put(asset,quote.price());
        });
        lastSpotPrices=Map.copyOf(updated);
        if(lastSpotPrices.equals(savedSpotPrices))return;
        try{
            var json=new JsonObject();
            lastSpotPrices.forEach((asset,value)->json.addProperty(asset.name(),value.toPlainString()));
            Files.createDirectories(lastSpotFile.getParent());
            Path temp=lastSpotFile.resolveSibling(lastSpotFile.getFileName()+".tmp");
            Files.writeString(temp,json.toString());
            try{Files.move(temp,lastSpotFile,ATOMIC_MOVE,REPLACE_EXISTING);}
            catch(java.nio.file.AtomicMoveNotSupportedException unsupported){Files.move(temp,lastSpotFile,REPLACE_EXISTING);}
            savedSpotPrices=lastSpotPrices;
        }catch(IOException error){LOG.warn("Cannot save last live spot prices",error);}
    }

    private String fetch(String url) throws IOException, InterruptedException {
        if (!url.startsWith(BINANCE)) return fetchResponse(url, false).body();
        final long generation;
        synchronized (modeLock) {
            if (!liveCryptoEnabled()) throw new IOException("Live crypto is disabled");
            generation = modeGeneration;
        }
        return spotRoute.fetch(url, generation, candidate -> {
            synchronized (modeLock) {
                if (!liveCryptoEnabled() || generation != modeGeneration) throw new IOException("Market mode changed");
            }
            String body = fetchResponse(candidate, false).body();
            synchronized (modeLock) {
                if (!liveCryptoEnabled() || generation != modeGeneration) throw new IOException("Market mode changed");
            }
            return body;
        });
    }

    // Both hosts are Binance's documented public Spot REST API. Only genuine
    // transport failures permit one retry, never provider denial or throttling.
    static final class SpotRoute {
        private record State(long generation, String base, boolean restricted) {}
        private final java.util.concurrent.atomic.AtomicReference<State> state =
                new java.util.concurrent.atomic.AtomicReference<>(new State(0, BINANCE, false));

        void reset(long generation) { state.set(new State(generation, BINANCE, false)); }

        private State requireGeneration(long generation) throws IOException {
            var current = state.get();
            if (current.generation() != generation) throw new IOException("Market mode changed");
            return current;
        }

        private void noteRestriction(long generation, IOException failure) {
            if (failure instanceof ProviderError provider && (provider.status() == 403 || provider.status() == 451)) {
                // Do not use official alternate hosts to bypass explicit access restrictions.
                state.updateAndGet(s -> s.generation() == generation ? new State(generation, s.base(), true) : s);
            }
        }

        String fetch(String url, long generation, MetadataFetcher request) throws IOException, InterruptedException {
            if (!url.startsWith(BINANCE)) throw new IOException("Invalid Spot market source");
            var selected = requireGeneration(generation);
            String suffix = url.substring(BINANCE.length());
            try {
                String body = request.fetch(selected.base() + suffix);
                requireGeneration(generation);
                return body;
            } catch (IOException first) {
                noteRestriction(generation, first);
                var before = requireGeneration(generation);
                if (selected.restricted() || before.restricted() || !canFailover(first)) throw first;
                String alternate = selected.base().equals(BINANCE) ? BINANCE_PUBLIC : BINANCE;
                try {
                    String body = request.fetch(alternate + suffix);
                    requireGeneration(generation);
                    validateAlternateBody(suffix, body);
                    var replacement = new State(generation, alternate, false);
                    if (state.compareAndSet(selected, replacement)) {
                        LOG.info("Binance Spot market data source switched to {}", URI.create(alternate).getHost());
                    }
                    requireGeneration(generation);
                    return body;
                } catch (IOException second) {
                    noteRestriction(generation, second);
                    throw second;
                }
            }
        }

        private static void validateAlternateBody(String suffix, String body) throws IOException {
            try {
                var json = JsonParser.parseString(body);
                if (suffix.startsWith("exchangeInfo")) {
                    if (!json.isJsonObject() || !json.getAsJsonObject().has("symbols")
                            || !json.getAsJsonObject().get("symbols").isJsonArray()
                            || json.getAsJsonObject().getAsJsonArray("symbols").isEmpty()) {
                        throw new IOException("Invalid alternate Spot metadata");
                    }
                } else if (!json.isJsonArray() || (json.getAsJsonArray().isEmpty() && !suffix.startsWith("klines"))) {
                    throw new IOException("Invalid alternate Spot data");
                }
            } catch (RuntimeException malformed) {
                throw new IOException("Invalid alternate Spot response", malformed);
            }
        }

        private static boolean canFailover(IOException error) {
            if (error instanceof ProviderError || error instanceof RateLimit) return false;
            boolean transport = false;
            Throwable cause = error;
            for (int depth = 0; cause != null && depth < 8; depth++) {
                if (cause instanceof javax.net.ssl.SSLHandshakeException
                        || cause instanceof javax.net.ssl.SSLPeerUnverifiedException
                        || cause instanceof java.security.cert.CertificateException
                        || cause instanceof java.util.concurrent.CancellationException) return false;
                if (cause instanceof java.net.http.HttpTimeoutException
                        || cause instanceof java.net.SocketTimeoutException
                        || cause instanceof java.io.EOFException) transport = true;
                String message = String.valueOf(cause.getMessage()).toLowerCase(java.util.Locale.ROOT);
                if (cause instanceof IOException && (message.contains("connection reset")
                        || message.contains("connection aborted") || message.contains("broken pipe")
                        || message.contains("buffer_underflow with eof")
                        || message.contains("unexpected end of stream") || message.contains("closed by peer"))) transport = true;
                if (cause.getCause() == cause) break;
                cause = cause.getCause();
            }
            return transport;
        }
    }

    private MarketSnapshot fetchMarketSnapshot(String url) throws IOException, InterruptedException {
        Instant started = Instant.now();
        var response = fetchResponse(url, true);
        Instant received = Instant.now();
        return new MarketSnapshot(response.body(), verifiedSnapshotTime(response.headers(), started, received));
    }

    static Instant verifiedSnapshotTime(java.net.http.HttpHeaders headers, Instant started, Instant received)
            throws IOException {
        // Explicitly reject intermediary cache replays. Date is origin evidence,
        // not an instruction to use our own wall clock to refresh old prices.
        var dates = headers.allValues("Date");
        if (dates.size() != 1 || received.isBefore(started)) throw new IOException("Missing or invalid market snapshot Date");
        final Instant date;
        try {
            date = java.time.ZonedDateTime.parse(dates.get(0), java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
        } catch (java.time.DateTimeException invalid) {
            throw new IOException("Invalid market snapshot Date", invalid);
        }
        // HTTP Date is only second-resolution; allow two seconds of rounding/skew
        // before request start, and never publish confirmation later than receipt.
        if (date.isBefore(started.minusSeconds(2)) || date.isAfter(received.plusSeconds(1))) {
            throw new IOException("Stale or future market snapshot Date");
        }
        var ages = headers.allValues("Age");
        if (ages.size() > 1 || (!ages.isEmpty() && !ages.get(0).trim().equals("0"))) {
            throw new IOException("Cached market snapshot Age");
        }
        String cachePolicy = String.join(",", headers.allValues("Cache-Control")).toLowerCase(java.util.Locale.ROOT);
        if (!Arrays.stream(cachePolicy.split(",")).map(String::trim)
                .anyMatch(s -> s.equals("no-cache") || s.equals("no-store"))) {
            throw new IOException("Market snapshot missing no-cache policy");
        }
        String indicators = (String.join(",", headers.allValues("X-Cache")) + ","
                + String.join(",", headers.allValues("CF-Cache-Status"))).toLowerCase(java.util.Locale.ROOT);
        if (indicators.contains("hit") || indicators.contains("stale") || indicators.contains("error")
                || indicators.contains("updating") || indicators.contains("revalidated")) {
            throw new IOException("Cached market snapshot");
        }
        return date.isAfter(received) ? received : date;
    }

    static String decodeMarketBody(byte[] bytes, String encoding) throws IOException {
        if (bytes.length > MAX_MARKET_BODY) throw new IOException("Market response body too large");
        String coding = encoding.trim().toLowerCase(java.util.Locale.ROOT);
        if (coding.isEmpty() || coding.equals("identity")) return new String(bytes, StandardCharsets.UTF_8);
        if (!coding.equals("gzip")) throw new IOException("Unsupported market Content-Encoding");
        try (var stream = new java.util.zip.GZIPInputStream(new java.io.ByteArrayInputStream(bytes))) {
            byte[] decoded = stream.readNBytes(MAX_MARKET_BODY + 1);
            if (decoded.length > MAX_MARKET_BODY) throw new IOException("Decoded market response too large");
            return new String(decoded, StandardCharsets.UTF_8);
        }
    }

    private MarketResponse fetchResponse(String url, boolean freshSnapshot) throws IOException, InterruptedException {
        // Binance supports gzip. Compression prevents the observed Java body
        // stalls, keeping the same endpoints and exact provider JSON.
        var builder = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5))
                .header("Accept-Encoding", "gzip").header("User-Agent", "Crypto Economy/1.2.0").GET();
        if (freshSnapshot) builder.header("Cache-Control", "no-cache").header("Pragma", "no-cache");
        HttpRequest request = builder.build();
        CompletableFuture<HttpResponse<byte[]>> pending;
        long generation;
        synchronized(modeLock){
            if(!liveCryptoEnabled())throw new IOException("Live crypto is disabled");
            generation=modeGeneration;
            pending=http.sendAsync(request,HttpResponse.BodyHandlers.ofByteArray());
            pendingHttp.add(pending);
        }
        HttpResponse<byte[]> result;
        try{
            result=pending.get(6, TimeUnit.SECONDS);
            synchronized(modeLock){
                if(!liveCryptoEnabled()||generation!=modeGeneration)throw new IOException("Market mode changed");
            }
        }catch(java.util.concurrent.TimeoutException timeout){
            pending.cancel(true);
            throw new java.net.http.HttpTimeoutException("Market response body timed out");
        }catch(java.util.concurrent.CancellationException stopped){
            throw new IOException("Market request cancelled",stopped);
        }catch(java.util.concurrent.ExecutionException error){
            if(error.getCause() instanceof IOException io)throw io;
            throw new IOException("Market request failed",error.getCause());
        }catch(InterruptedException stopped){
            pending.cancel(true);
            throw stopped;
        }finally{
            synchronized(modeLock){pendingHttp.remove(pending);}
        }
        if (result.statusCode() == 429 || result.statusCode() == 418) {
            throw new RateLimit(Math.max(30, result.headers().firstValueAsLong("Retry-After").orElse(60)));
        }
        String body = decodeMarketBody(result.body(), String.join(",", result.headers().allValues("Content-Encoding")));
        if (result.statusCode() != 200) {
            throw new ProviderError(result.statusCode(), body);
        }
        return new MarketResponse(body, result.headers());
    }

    static final class ProviderError extends IOException {
        private final int status;
        private final boolean invalidSymbol;

        ProviderError(int status, String body) {
            super("Market data HTTP " + status);
            this.status = status;
            boolean invalid = false;
            if (status == 400) {
                try {
                    var code = JsonParser.parseString(body).getAsJsonObject().get("code");
                    invalid = code != null && code.getAsInt() == -1121;
                } catch (RuntimeException malformed) {
                    // A generic HTTP failure must never mark a pair as delisted.
                }
            }
            this.invalidSymbol = invalid;
        }

        int status() { return status; }
        boolean invalidSymbol() { return invalidSymbol; }
    }

    private static String describeFailure(Throwable error) {
        StringBuilder message = new StringBuilder(error.toString());
        Throwable cause = error.getCause();
        for (int depth = 0; cause != null && depth < 4; depth++) {
            message.append(" <- ").append(cause);
            if (cause.getCause() == cause) break;
            cause = cause.getCause();
        }
        return message.toString();
    }

    private static long retry(int failures, int maximum, Exception error) {
        long delay = Math.min(maximum, 1L << Math.min(failures, 12));
        return error instanceof RateLimit limit ? Math.max(delay, limit.retryAfter) : delay;
    }

    private void schedule(Runnable task, long millis) {
        if (!closed.get() && !Thread.currentThread().isInterrupted()) {
            try {
                worker.schedule(task, millis, TimeUnit.MILLISECONDS);
            } catch (java.util.concurrent.RejectedExecutionException ignored) {
                // Server stopped between the check and scheduling.
            }
        }
    }

    static Map<MarketAsset, PairStatus> parsePairs(String json) {
        return parsePairs(json, false);
    }

    static Map<MarketAsset, PairStatus> parsePairs(String json, boolean futures) {
        JsonArray symbols = JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("symbols");
        if (symbols.isEmpty()) {
            throw new IllegalArgumentException("Empty Binance market listing");
        }
        var result = new EnumMap<MarketAsset, PairStatus>(MarketAsset.class);
        var symbolsByName = futures ? FUTURES_SYMBOLS : SYMBOLS;
        symbolsByName.values().forEach(asset -> result.put(asset, PairStatus.DELISTED));
        for (JsonElement symbol : symbols) {
            JsonObject row = symbol.getAsJsonObject();
            MarketAsset asset = symbolsByName.get(row.get("symbol").getAsString());
            if (asset != null) {
                result.put(asset, row.get("status").getAsString().equals("TRADING")
                        ? PairStatus.TRADING : PairStatus.PAUSED);
            }
        }
        return Map.copyOf(result);
    }

    static Map<MarketAsset, FuturesQuote> parseFutures(String prices, String marks) {
        var marksByAsset = parseFuturesPrices(marks, "markPrice");
        var result = new EnumMap<MarketAsset, FuturesQuote>(MarketAsset.class);
        parseFuturesPrices(prices, "price").forEach((asset, last) -> {
            var mark = marksByAsset.get(asset);
            if (mark != null) {
                result.put(asset, combine(last, mark));
            }
        });
        return Map.copyOf(result);
    }

    private static FuturesQuote combine(TimedPrice last, TimedPrice mark) {
        return new FuturesQuote(last.value(), mark.value(), last.time().isBefore(mark.time()) ? last.time() : mark.time());
    }

    static Map<MarketAsset, TimedPrice> parseFuturesPrices(String json, String field) {
        var prices = new EnumMap<MarketAsset, TimedPrice>(MarketAsset.class);
        for (JsonElement item : JsonParser.parseString(json).getAsJsonArray()) {
            JsonObject row = item.getAsJsonObject();
            MarketAsset asset = FUTURES_SYMBOLS.get(row.get("symbol").getAsString());
            if (asset != null) {
                BigDecimal multiplier = BigDecimal.valueOf(asset.contractMultiplier());
                var observation = new TimedPrice(positive(row.get(field)).divide(multiplier),
                        Instant.ofEpochMilli(row.get("time").getAsLong()));
                if (prices.putIfAbsent(asset, observation) != null) {
                    throw new IllegalArgumentException("Duplicate Binance futures price");
                }
            }
        }
        return Map.copyOf(prices);
    }

    private Set<MarketAsset> changedFutures(Map<MarketAsset, TimedPrice> previous,
                                            Map<MarketAsset, TimedPrice> next, Instant now, boolean refreshAll) {
        var changed = java.util.EnumSet.noneOf(MarketAsset.class);
        next.forEach((asset, price) -> {
            var old = previous.get(asset);
            if (refreshAll || old == null || !within(old.time(), now, quoteFreshness)
                    || old.value().compareTo(price.value()) != 0) {
                changed.add(asset);
            }
        });
        return changed;
    }

    static Map<MarketAsset, TimedPrice> verifiedFuturesSnapshot(Map<MarketAsset, TimedPrice> prices,
            Instant confirmedAt, Instant now, boolean mark) {
        var result = new EnumMap<MarketAsset, TimedPrice>(MarketAsset.class);
        prices.forEach((asset, price) -> {
            if (!price.tradeTime().isAfter(Instant.EPOCH)
                    || price.tradeTime().isAfter(now.plus(FRESHNESS))
                    || price.tradeTime().isAfter(confirmedAt.plus(FRESHNESS))) return;
            // For last price, the authenticated snapshot confirms the same latest
            // transaction even if nobody has traded for >10s. Mark must instead
            // remain fresh by its actual own event timestamp.
            result.put(asset, !mark && confirmedAt.isAfter(price.tradeTime()) ? price.withProof(confirmedAt) : price);
        });
        return Map.copyOf(result);
    }

    static Map<MarketAsset, TimedPrice> newestFutures(Map<MarketAsset, TimedPrice> previous,
                                                     Map<MarketAsset, TimedPrice> received, Instant now) {
        var latest = new EnumMap<MarketAsset, TimedPrice>(MarketAsset.class);
        latest.putAll(previous);
        Instant futureLimit = now.plus(FRESHNESS);
        received.forEach((asset, price) -> {
            var old = previous.get(asset);
            if (price.tradeTime().isAfter(futureLimit) || price.time().isAfter(futureLimit)) {
                // Invalid future-dated observation cannot authorize execution.
                if (old != null) latest.put(asset, new TimedPrice(old.value(), old.tradeTime()));
                return;
            }
            if (old != null && !old.tradeTime().isAfter(futureLimit)) {
                if (price.tradeTime().isBefore(old.tradeTime())) return;
                if (price.tradeTime().equals(old.tradeTime())) {
                    // Same instant with different price is ambiguous. Do not renew
                    // the previous evidence; retain its original trade time only.
                    if (price.value().compareTo(old.value()) != 0) {
                        latest.put(asset, new TimedPrice(old.value(), old.tradeTime()));
                        return;
                    }
                    if (!price.time().isAfter(old.time())) return;
                }
            }
            latest.put(asset, price);
        });
        // Missing rows keep the original bounded confirmation, never renew it.
        return Map.copyOf(latest);
    }

    static Map<MarketAsset, Quote> parseQuotes(String json) {
        return parseTickers(json, SYMBOLS, false);
    }

    private static Map<MarketAsset, Quote> parseTickers(String json, Map<String, MarketAsset> symbols, boolean futures) {
        var result = new EnumMap<MarketAsset, Quote>(MarketAsset.class);
        for (JsonElement item : JsonParser.parseString(json).getAsJsonArray()) {
            JsonObject row = item.getAsJsonObject();
            MarketAsset asset = symbols.get(row.get("symbol").getAsString());
            if (asset != null) {
                BigDecimal price = positive(row.get("lastPrice"));
                BigDecimal high = positive(row.get("highPrice"));
                BigDecimal low = positive(row.get("lowPrice"));
                BigDecimal volume = decimal(row.get("volume"));
                if (low.compareTo(price) > 0 || high.compareTo(price) < 0 || volume.signum() < 0) {
                    throw new IllegalArgumentException("Invalid Binance ticker values");
                }
                BigDecimal multiplier = BigDecimal.valueOf(futures ? asset.contractMultiplier() : 1);
                result.put(asset, new Quote(price.divide(multiplier), decimal(row.get("priceChangePercent")),
                        high.divide(multiplier), low.divide(multiplier), volume.multiply(multiplier),
                        Instant.ofEpochMilli(row.get("closeTime").getAsLong()),
                        row.has("lastId") && !row.get("lastId").isJsonNull() ? row.get("lastId").getAsLong() : null, null));
            }
        }
        return Map.copyOf(result);
    }

    static Map<MarketAsset, Supply> parseSupplies(String json) {
        var result = new EnumMap<MarketAsset, Supply>(MarketAsset.class);
        for (JsonElement item : JsonParser.parseString(json).getAsJsonArray()) {
            JsonObject row = item.getAsJsonObject();
            MarketAsset asset = GECKO_IDS.get(row.get("id").getAsString());
            if (asset != null && row.has("circulating_supply") && !row.get("circulating_supply").isJsonNull()
                    && row.has("market_cap") && !row.get("market_cap").isJsonNull()) {
                BigDecimal circulating = decimal(row.get("circulating_supply"));
                BigDecimal marketCap = decimal(row.get("market_cap"));
                if (circulating.signum() > 0 && marketCap.signum() >= 0) {
                    result.put(asset, new Supply(circulating, marketCap));
                }
            }
        }
        if (result.isEmpty()) {
            throw new IllegalArgumentException("No usable CoinGecko supply");
        }
        return result;
    }

    static List<Candle> parseCandles(String json) {
        return parseCandles(json, 1);
    }

    static List<Candle> parseCandles(String json, int multiplier) {
        var result = new java.util.ArrayList<Candle>();
        long last = -1;
        for (JsonElement item : JsonParser.parseString(json).getAsJsonArray()) {
            JsonArray row = item.getAsJsonArray();
            long opened = row.get(0).getAsLong();
            long closed = row.get(6).getAsLong();
            BigDecimal open = positive(row.get(1));
            BigDecimal high = positive(row.get(2));
            BigDecimal low = positive(row.get(3));
            BigDecimal close = positive(row.get(4));
            BigDecimal volume = decimal(row.get(5));
            if (opened <= last || closed < opened || high.compareTo(open.max(close)) < 0
                    || low.compareTo(open.min(close)) > 0 || volume.signum() < 0) {
                throw new IllegalArgumentException("Invalid Binance candle");
            }
            BigDecimal factor = BigDecimal.valueOf(multiplier);
            result.add(new Candle(opened, open.divide(factor), high.divide(factor), low.divide(factor),
                    close.divide(factor), volume.multiply(factor), closed));
            last = opened;
        }
        return List.copyOf(result);
    }

    private static BigDecimal decimal(JsonElement element) {
        String raw = element.getAsString();
        if (raw.length() > 64) {
            throw new IllegalArgumentException("Invalid market decimal");
        }
        BigDecimal value = new BigDecimal(raw);
        if (Math.abs((long) value.scale()) > 40 || value.precision() > 40) {
            throw new IllegalArgumentException("Invalid market precision");
        }
        return value;
    }

    private static BigDecimal positive(JsonElement element) {
        BigDecimal value = decimal(element);
        if (value.signum() <= 0) {
            throw new IllegalArgumentException("Nonpositive market price");
        }
        return value;
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8);
    }

    private static final class RateLimit extends IOException {
        private final long retryAfter;

        private RateLimit(long retryAfter) {
            super("Market data provider throttled requests");
            this.retryAfter = retryAfter;
        }
    }

    @Override
    public void close() {
        closed.set(true);
        worker.shutdownNow();
    }
}

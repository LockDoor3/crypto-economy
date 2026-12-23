package com.sss.cryptoexchange.client;

import com.google.gson.Gson;
import com.mojang.logging.LogUtils;
import com.sss.cryptoexchange.ExchangeConfig;
import com.sss.cryptoexchange.economy.MarketAsset;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class ExchangePreferences {
    private static final Gson JSON = new Gson();
    private static final int MAX_BYTES = 256_000;
    static final List<String> INTERVALS = List.of("1m", "5m", "15m", "30m", "1h", "4h", "1d", "1w", "1M");

    // Whitelist only reusable view choices. Never serialize amounts, quotes, dialog callbacks or transaction IDs.
    enum Tab { SPOT, FUTURES, PORTFOLIO, HISTORY, SETTINGS }
    enum Sort { NAME, PRICE, CHANGE, VOLUME }
    enum HistoryFilter { ALL, TRN, SPT, FUT, MIN, SHOP, REALTY }
    enum SimpleRange {
        DAY("15m",96), WEEK("4h",42), MONTH("1d",30), YEAR("1w",53);
        final String interval;
        final int candles;
        SimpleRange(String interval,int candles){this.interval=interval;this.candles=candles;}
    }
    boolean advancedView;
    Tab advancedTab = Tab.SPOT, simpleTab = Tab.PORTFOLIO;
    Tab advancedWorkspace = Tab.SPOT, simpleWorkspace = Tab.PORTFOLIO;
    Sort sort = Sort.NAME;
    HistoryFilter historyFilter = HistoryFilter.ALL;
    SimpleRange simpleRange = SimpleRange.DAY;
    int portfolioPeriod = 3, statisticsPeriod = 4;
    PortfolioAnalytics.Market statisticsMarket = PortfolioAnalytics.Market.ALL;
    boolean portfolioStats, spotBuying = true, futuresBuying = true;
    String spotKind = "market", futuresKind = "market";

    Tab currentTab() { return advancedView ? advancedTab : simpleTab; }
    void visit(Tab tab) {
        if (advancedView) { advancedTab=tab; if(tab!=Tab.SETTINGS) advancedWorkspace=tab; }
        else { simpleTab=tab==Tab.FUTURES?Tab.PORTFOLIO:tab; if(simpleTab!=Tab.SETTINGS) simpleWorkspace=simpleTab; }
    }
    Tab switchMode() {
        advancedView=!advancedView;
        return advancedView ? advancedWorkspace : simpleWorkspace;
    }
    static String validKind(String kind, boolean futures, boolean buy) {
        if ("limit".equals(kind)) return "limit";
        if (!futures && !buy && ("stop_loss".equals(kind) || "take_profit".equals(kind)
                || "trailing_absolute".equals(kind) || "trailing_percent".equals(kind))) return kind;
        return "market";
    }
    private void normalizeView() {
        if (advancedTab == null) advancedTab=Tab.SPOT;
        if (simpleTab == null || simpleTab == Tab.FUTURES) simpleTab=Tab.PORTFOLIO;
        if (advancedWorkspace == null || advancedWorkspace == Tab.SETTINGS) advancedWorkspace=Tab.SPOT;
        if (simpleWorkspace == null || simpleWorkspace == Tab.FUTURES || simpleWorkspace == Tab.SETTINGS) simpleWorkspace=Tab.PORTFOLIO;
        if (sort == null) sort=Sort.NAME;
        if (historyFilter == null) historyFilter=HistoryFilter.ALL;
        if (simpleRange == null) simpleRange=SimpleRange.DAY;
        if (statisticsMarket == null) statisticsMarket=PortfolioAnalytics.Market.ALL;
        if (portfolioPeriod < 1 || portfolioPeriod > 4) portfolioPeriod=3;
        if (statisticsPeriod < 1 || statisticsPeriod > 4) statisticsPeriod=4;
        spotKind=validKind(spotKind,false,spotBuying);
        futuresKind=validKind(futuresKind,true,futuresBuying);
    }

    boolean notifications = true;
    boolean interfaceSounds = true;
    boolean volumeBars;
    boolean tradeMarkers = true;
    boolean chartGrid = true;
    boolean crosshair = true;
    boolean currentPriceLine = true;
    boolean autoScale = true;
    boolean line;
    int soundVolume = 30;
    int notificationSeconds = 5;
    int refreshSeconds = 1;
    int leverage = 1;
    float animationSpeed = 1F;
    String interval = "1h";
    MarketAsset asset = MarketAsset.BTC;
    Set<MarketAsset> favorites = new HashSet<>();
    Set<String> welcomed = new HashSet<>();

    private static ExchangePreferences parse(String json) {
        if (json == null || json.isEmpty() || json.length() >= MAX_BYTES
                || json.getBytes(StandardCharsets.UTF_8).length >= MAX_BYTES) return null;
        var result = JSON.fromJson(json, ExchangePreferences.class);
        if (result == null || result.favorites == null || result.welcomed == null || result.asset == null
                || !INTERVALS.contains(result.interval == null ? "" : result.interval)) return null;
        result.leverage = Math.max(1, Math.min(125, result.leverage));
        result.soundVolume = Math.max(0, Math.min(100, result.soundVolume));
        result.notificationSeconds = Math.max(2, Math.min(10, result.notificationSeconds));
        result.animationSpeed = Float.isFinite(result.animationSpeed)
                ? Math.max(0.75F, Math.min(1.5F, result.animationSpeed)) : 1F;
        if (!Set.of(1, 2, 3, 4, 5, 10, 15, 30, 60).contains(result.refreshSeconds)) result.refreshSeconds = 1;
        result.normalizeView();
        return result;
    }

    /** Used by the unified CLIENT config; blank represents defaults before any UI edit. */
    public static boolean validConfigValue(Object value) {
        if (!(value instanceof String text)) return false;
        try {
            return text.isEmpty() || parse(text) != null;
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    /** Read only. The migration coordinator decides whether/when to archive the legacy file. */
    public static String legacyJson(Path path) {
        try {
            if (!Files.isRegularFile(path) || Files.size(path) >= MAX_BYTES) return null;
            byte[] bytes;
            try (var in = Files.newInputStream(path)) {
                bytes = in.readNBytes(MAX_BYTES);
            }
            if (bytes.length >= MAX_BYTES) return null;
            var json = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            var preferences = parse(json);
            return preferences == null ? null : JSON.toJson(preferences);
        } catch (IOException | RuntimeException error) {
            LogUtils.getLogger().warn("Could not migrate Crypto Economy exchange preferences", error);
            return null;
        }
    }

    static ExchangePreferences load() {
        try {
            var preferences = parse(ExchangeConfig.readUiPreferences());
            if (preferences != null) return preferences;
        } catch (RuntimeException error) {
            LogUtils.getLogger().warn("Could not read Crypto Economy exchange preferences", error);
        }
        return new ExchangePreferences();
    }

    void save() {
        try {
            ExchangeConfig.writeUiPreferences(JSON.toJson(this));
        } catch (RuntimeException error) {
            LogUtils.getLogger().warn("Could not save Crypto Economy exchange preferences", error);
        }
    }
}

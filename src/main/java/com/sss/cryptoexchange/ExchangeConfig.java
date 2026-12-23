package com.sss.cryptoexchange;

import com.sss.cryptoeconomy.UnifiedConfig;
import com.sss.cryptoexchange.client.ExchangePreferences;
import com.sss.cryptoexchange.market.MarketData;
import net.minecraftforge.common.ForgeConfigSpec;


public final class ExchangeConfig {
    private static final ForgeConfigSpec.IntValue QUOTE_UPDATE_INTERVAL;
    public static final ForgeConfigSpec.BooleanValue LIVE_CRYPTO;
    private static final ForgeConfigSpec.IntValue QUOTE_STALE_TIMEOUT;
    private static final ForgeConfigSpec.IntValue SUPPLY_UPDATE_INTERVAL;
    private static final ForgeConfigSpec.IntValue CANDLE_COUNT;
    public static final String UI_PREFERENCES_KEY = "exchangeUiPreferences";
    private static final ForgeConfigSpec.ConfigValue<String> UI_PREFERENCES;

    static {
        ForgeConfigSpec.Builder builder = UnifiedConfig.serverBuilder();
        builder.push("market_data");
        LIVE_CRYPTO=builder.comment("Use live public market feeds; off uses the bundled fixed spot prices.")
                .define("liveCrypto",true);
        QUOTE_UPDATE_INTERVAL = builder.defineInRange("quote_update_interval_ms", 1000, 1000, 10000);
        QUOTE_STALE_TIMEOUT = builder.defineInRange("quote_stale_timeout_ms", 10000, 10000, 10000);
        SUPPLY_UPDATE_INTERVAL = builder.defineInRange("supply_update_interval_seconds", 3600, 900, 86400);
        CANDLE_COUNT = builder.defineInRange("initial_candle_count", 300, 1, 500);
        builder.pop();
        UI_PREFERENCES = UnifiedConfig.clientBuilder()
                .comment("Crypto Exchange chart, input, notifications and onboarding preferences.")
                .define(UI_PREFERENCES_KEY, "", ExchangePreferences::validConfigValue);
    }

    private ExchangeConfig() {}

    static void contributeConfigs() {}

    public static String readUiPreferences() {
        var spec = UnifiedConfig.clientSpec();
        return spec != null && spec.isLoaded() ? UI_PREFERENCES.get() : "";
    }

    public static void writeUiPreferences(String json) {
        var spec = UnifiedConfig.clientSpec();
        if (spec == null || !spec.isLoaded() || !ExchangePreferences.validConfigValue(json)
                || UI_PREFERENCES.get().equals(json)) return;
        UI_PREFERENCES.set(json);
        spec.save();
    }

    public static boolean liveCryptoEnabled(){
        var spec=UnifiedConfig.serverSpec();
        return spec==null||!spec.isLoaded()||LIVE_CRYPTO.get();
    }

    public static MarketData.Settings marketSettings() {
        return new MarketData.Settings(QUOTE_UPDATE_INTERVAL.get(), QUOTE_STALE_TIMEOUT.get(),
                SUPPLY_UPDATE_INTERVAL.get(), CANDLE_COUNT.get());
    }

}

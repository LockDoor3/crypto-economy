package com.sss.cryptoeconomy;

import com.sss.gambling.GamblingApp;
import com.sss.mining.Mining;
import com.sss.cryptoexchange.CryptoExchange;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;

/** The one Forge owner and one spec per config scope for all Crypto Economy features. */
public final class UnifiedConfig {
    public static final String DIRECTORY = CryptoEconomy.ID;
    public static final String CLIENT_FILE = DIRECTORY + "/" + CryptoEconomy.ID + "-client.toml";
    public static final String SERVER_FILE = DIRECTORY + "/" + CryptoEconomy.ID + "-server.toml";
    private static final ModConfigSpec.Builder CLIENT = new ModConfigSpec.Builder();
    private static final ModConfigSpec.Builder SERVER = new ModConfigSpec.Builder();
    private static ModConfigSpec clientSpec;
    private static ModConfigSpec serverSpec;

    private UnifiedConfig() {}

    public static ModConfigSpec.Builder clientBuilder() { return CLIENT; }
    public static ModConfigSpec.Builder serverBuilder() { return SERVER; }
    public static ModConfigSpec clientSpec() { return clientSpec; }
    public static ModConfigSpec serverSpec() { return serverSpec; }

    static void register(ModContainer loading) {
        if (clientSpec != null || serverSpec != null) throw new IllegalStateException("Economy configs already registered");
        LaptopCatalog.contributeConfig();
        RealtyAccessSettings.contributeConfig();
        MiningPayoutSettings.contributeConfig();
        MeMarketSettings.contribute();
        AchievementSettings.contributeConfig();
        com.sss.cryptoeconomy.realty.RealtyListPreferences.register(CLIENT);
        Mining.contributeConfigs();
        CryptoExchange.contributeConfigs();
        GamblingApp.contributeConfigs();
        clientSpec = CLIENT.build();
        serverSpec = SERVER.build();
        ConfigMigration.migrateTemplates();
        loading.registerConfig(ModConfig.Type.CLIENT, clientSpec, CLIENT_FILE);
        loading.registerConfig(ModConfig.Type.SERVER, serverSpec, SERVER_FILE);
    }
}
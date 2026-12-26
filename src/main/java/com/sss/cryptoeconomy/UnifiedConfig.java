package com.sss.cryptoeconomy;

import com.sss.gambling.GamblingApp;
import com.sss.mining.Mining;
import com.sss.cryptoexchange.CryptoExchange;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

/** The one Forge owner and one spec per config scope for all Crypto Economy features. */
public final class UnifiedConfig {
    public static final String DIRECTORY = CryptoEconomy.ID;
    public static final String CLIENT_FILE = DIRECTORY + "/" + CryptoEconomy.ID + "-client.toml";
    public static final String SERVER_FILE = DIRECTORY + "/" + CryptoEconomy.ID + "-server.toml";
    private static final ForgeConfigSpec.Builder CLIENT = new ForgeConfigSpec.Builder();
    private static final ForgeConfigSpec.Builder SERVER = new ForgeConfigSpec.Builder();
    private static ForgeConfigSpec clientSpec;
    private static ForgeConfigSpec serverSpec;

    private UnifiedConfig() {}

    public static ForgeConfigSpec.Builder clientBuilder() { return CLIENT; }
    public static ForgeConfigSpec.Builder serverBuilder() { return SERVER; }
    public static ForgeConfigSpec clientSpec() { return clientSpec; }
    public static ForgeConfigSpec serverSpec() { return serverSpec; }

    static void register() {
        if (clientSpec != null || serverSpec != null) throw new IllegalStateException("Economy configs already registered");
        LaptopCatalog.contributeConfig();
        RealtyAccessSettings.contributeConfig();
        MiningPayoutSettings.contributeConfig();
        AchievementSettings.contributeConfig();
        MeMarketSettings.contribute();
        com.sss.cryptoeconomy.realty.RealtyListPreferences.register(CLIENT);
        Mining.contributeConfigs();
        CryptoExchange.contributeConfigs();
        GamblingApp.contributeConfigs();
        clientSpec = CLIENT.build();
        serverSpec = SERVER.build();
        ConfigMigration.migrateTemplates();
        var loading = ModLoadingContext.get();
        loading.registerConfig(ModConfig.Type.CLIENT, clientSpec, CLIENT_FILE);
        loading.registerConfig(ModConfig.Type.SERVER, serverSpec, SERVER_FILE);
    }
}
package com.sss.cryptoexchange;

import com.sss.cryptoexchange.client.ExchangePreferences;
import com.sss.cryptoexchange.network.ExchangeWire;

import java.nio.file.Path;
import net.minecraftforge.eventbus.api.IEventBus;


public final class CryptoExchange {
    public static final String RESOURCE_ID = "crypto_exchange";
    public static final String LEGACY_ID = "projecte_crypto"; // Existing menu/packet IDs only

    private CryptoExchange() {}

    public static void register(IEventBus bus) {
        com.sss.cryptoexchange.economy.ExchangeMenu.MENUS.register(bus);
        ExchangeWire.register();
    }

    public static void contributeConfigs() {
        ExchangeConfig.contributeConfigs();
    }

    public static String legacyUiPreferences(Path legacyPath) {
        return ExchangePreferences.legacyJson(legacyPath);
    }
}

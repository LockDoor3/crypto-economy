package com.sss.cryptoeconomy;

import net.neoforged.neoforge.common.ModConfigSpec;

final class MeMarketSettings {
    private static final ModConfigSpec.BooleanValue ENABLED = UnifiedConfig.serverBuilder()
            .comment("Enable virtual, purchase-only ME Market Interfaces. Existing physical markets are unaffected.")
            .define("meMarketEnabled", true);

    static void contribute() {}
    static boolean enabled() {
        var spec = UnifiedConfig.serverSpec();
        return spec != null && spec.isLoaded() && ENABLED.get();
    }
    private MeMarketSettings() {}
}

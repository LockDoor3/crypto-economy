package com.sss.cryptoeconomy;

import net.minecraftforge.common.ForgeConfigSpec;

final class MeMarketSettings {
    private static final ForgeConfigSpec.BooleanValue ENABLED = UnifiedConfig.serverBuilder()
            .comment("Enable virtual, purchase-only ME Market Interfaces. Existing physical markets are unaffected.")
            .define("meMarketEnabled", true);

    static void contribute() {}
    static boolean enabled() {
        var spec = UnifiedConfig.serverSpec();
        return spec != null && spec.isLoaded() && ENABLED.get();
    }
    private MeMarketSettings() {}
}

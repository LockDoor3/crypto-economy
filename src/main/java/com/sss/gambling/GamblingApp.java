package com.sss.gambling;

import com.sss.cryptoeconomy.UnifiedConfig;
import net.neoforged.bus.api.IEventBus;

/** Gambling application bootstrapped by the single Crypto Economy mod. */
public final class GamblingApp {
    public static final String RESOURCE_ID = "gambling";
    public static final String LEGACY_ID = "projecte_gambling"; // Existing sound/packet IDs only

    private GamblingApp() {}

    /** Server preference for the laptop application only, independent of commands and game rules. */
    public static boolean laptopAppEnabled() {
        var spec = UnifiedConfig.serverSpec();
        return spec != null && spec.isLoaded() ? GamblingConfig.LAPTOP_APP.get() : GamblingConfig.LAPTOP_APP.getDefault();
    }

    public static void contributeConfigs() { GamblingConfig.contribute(); }

    public static void register(IEventBus bus) {
        GamblingSounds.register(bus);
        bus.addListener(GamblingNetwork::register);
    }
}

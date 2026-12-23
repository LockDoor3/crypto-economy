package com.sss.cryptoeconomy;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.ForgeConfigSpec;

/** Durable local catalogue controls only. Never stores item stacks, quotes, buy quantities or confirmations. */
final class ShopViewPreferences {
    private static Store live;
    static void contribute() { live = new Store(UnifiedConfig.clientBuilder()); }
    static Store live() { return live; }

    record View(int sort, boolean studiedOnly, String category) {}

    static final class Store {
        private final ForgeConfigSpec.IntValue sort;
        private final ForgeConfigSpec.BooleanValue studiedOnly;
        private final ForgeConfigSpec.ConfigValue<String> category;
        Store(ForgeConfigSpec.Builder builder) {
            sort = builder.defineInRange("shopCatalogueSort", 2, 0, 2);
            studiedOnly = builder.define("shopCatalogueStudiedOnly", false);
            category = builder.define("shopCatalogueCategory", "", value -> value instanceof String key
                    && (key.isEmpty() || (key.length() <= 256 && ResourceLocation.tryParse(key) != null)));
        }
        View read() { return new View(sort.get(), studiedOnly.get(), category.get()); }
        void save(View view, Runnable flush) {
            if (read().equals(view)) return;
            sort.set(view.sort());
            studiedOnly.set(view.studiedOnly());
            category.set(view.category());
            try {
                flush.run();
            } catch (RuntimeException error) {
                LogUtils.getLogger().warn("Could not save shop catalogue settings", error);
            }
        }
    }

    private ShopViewPreferences() {}
}

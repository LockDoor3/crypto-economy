package com.sss.cryptoeconomy;

import com.electronwill.nightconfig.core.Config;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import net.minecraftforge.common.ForgeConfigSpec;

/** Per-world server settings for Realty. Hard ceilings are also used to read old accepted jobs. */
public final class RealtyAccessSettings {
    public static final long DEFAULT_PRICE_CENTS = 500_000L, MAX_PRICE_CENTS = 100_000_000_000L;
    public static final int MIB = 1024 * 1024;
    public static final int DEFAULT_CHANGES=2_500_000, DEFAULT_SCAN_CELLS=5_000_000, DEFAULT_SCHEME_CELLS=5_000_000;
    public static final int MAX_CHANGES = 10*DEFAULT_CHANGES, MAX_SCAN_CELLS = 10*DEFAULT_SCAN_CELLS,
            MAX_SCHEME_CELLS = 10*DEFAULT_SCHEME_CELLS;
    public static final int DEFAULT_COMPRESSED_MIB=8, DEFAULT_DECODED_MIB=128;
    public static final int MAX_COMPRESSED_MIB=64*DEFAULT_COMPRESSED_MIB, MAX_DECODED_MIB=64*DEFAULT_DECODED_MIB;
    public static final long MAX_COMPRESSED_BYTES=(long)MAX_COMPRESSED_MIB*MIB, MAX_DECODED_BYTES=(long)MAX_DECODED_MIB*MIB;
    public static final int MAX_RADIUS = 500;

    public static final ForgeConfigSpec.BooleanValue APP_ENABLED;
    public static final ForgeConfigSpec.BooleanValue FEE_ENABLED;
    private static final ForgeConfigSpec.LongValue PRICE;
    private static final ForgeConfigSpec.IntValue CHANGES, SCAN, SCHEME, COMPRESSED, DECODED, RADIUS;

    static {
        var builder = UnifiedConfig.serverBuilder();
        builder.push("realty");
        APP_ENABLED = builder.comment("Allow access to Realty and new orders. Existing orders are not cancelled.")
                .define("enabled", true);
        FEE_ENABLED = builder.comment("Charge the one-time Realty app access fee. Off makes entry free without granting a permanent purchase.")
                .define("accessFeeEnabled", true);
        PRICE = builder.comment("One-time access fee, in whole cents of virtual USDT.")
                .defineInRange("accessFeeCents", DEFAULT_PRICE_CENTS, 1, MAX_PRICE_CENTS);
        CHANGES = builder.comment("Maximum world block changes allowed in a new order (placements and clearing).")
                .defineInRange("maxBuildChanges", DEFAULT_CHANGES, 1, MAX_CHANGES);
        SCAN = builder.comment("Maximum site cells inspected for one new order, including air in full replacement mode.")
                .defineInRange("maxSiteCells", DEFAULT_SCAN_CELLS, 1, MAX_SCAN_CELLS);
        SCHEME = builder.comment("Maximum total cells in a scheme, including air.")
                .defineInRange("maxSchemeCells", DEFAULT_SCHEME_CELLS, 1, MAX_SCHEME_CELLS);
        COMPRESSED = builder.comment("Maximum compressed schematic size in MiB.")
                .defineInRange("maxCompressedMiB", DEFAULT_COMPRESSED_MIB, 1, MAX_COMPRESSED_MIB);
        DECODED = builder.comment("Maximum decoded schematic NBT budget in MiB.")
                .defineInRange("maxDecodedMiB", DEFAULT_DECODED_MIB, 1, MAX_DECODED_MIB);
        RADIUS = builder.comment("Maximum distance in blocks from the server-registered purchase point.")
                .defineInRange("maxPlacementRadius", MAX_RADIUS, 1, MAX_RADIUS);
        builder.pop();
    }

    private RealtyAccessSettings() {}

    static void contributeConfig() {}

    public record Settings(boolean feeEnabled, long priceCents, int maxChanges, int maxScanCells,
                           int maxSchemeCells, long maxCompressedBytes, long maxDecodedBytes, int maxRadius,
                           boolean appEnabled) {
        public Settings(boolean feeEnabled, long priceCents, int maxChanges, int maxScanCells,
                        int maxSchemeCells, long maxCompressedBytes, long maxDecodedBytes, int maxRadius) {
            this(feeEnabled, priceCents, maxChanges, maxScanCells, maxSchemeCells,
                    maxCompressedBytes, maxDecodedBytes, maxRadius, true);
        }
        public Settings withAppEnabled(boolean enabled) {
            return new Settings(feeEnabled,priceCents,maxChanges,maxScanCells,maxSchemeCells,
                    maxCompressedBytes,maxDecodedBytes,maxRadius,enabled);
        }
        public Settings {
            if (priceCents < 1 || priceCents > MAX_PRICE_CENTS || !valid(maxChanges, MAX_CHANGES)
                    || !valid(maxScanCells, MAX_SCAN_CELLS) || !valid(maxSchemeCells, MAX_SCHEME_CELLS)
                    || !valid(maxCompressedBytes, MAX_COMPRESSED_BYTES) || maxCompressedBytes % MIB != 0
                    || !valid(maxDecodedBytes, MAX_DECODED_BYTES) || maxDecodedBytes % MIB != 0
                    || !valid(maxRadius, MAX_RADIUS)) {
                throw new IllegalArgumentException("Invalid Realty settings");
            }
        }
        private static boolean valid(long value, long max) { return value > 0 && value <= max; }
    }

    public static Settings defaults() {
        return new Settings(true, DEFAULT_PRICE_CENTS, DEFAULT_CHANGES, DEFAULT_SCAN_CELLS, DEFAULT_SCHEME_CELLS,
                (long)DEFAULT_COMPRESSED_MIB*MIB, (long)DEFAULT_DECODED_MIB*MIB, MAX_RADIUS);
    }

    public static synchronized Settings snapshot() {
        var spec = UnifiedConfig.serverSpec();
        if (spec == null || !spec.isLoaded()) return defaults();
        return new Settings(FEE_ENABLED.get(), PRICE.get(), CHANGES.get(), SCAN.get(), SCHEME.get(),
                COMPRESSED.get() * (long)MIB, DECODED.get() * (long)MIB, RADIUS.get(), APP_ENABLED.get());
    }

    public static boolean feeEnabled() { return snapshot().feeEnabled(); }

    public static synchronized boolean appEnabled() {
        var spec = UnifiedConfig.serverSpec();
        return spec == null || !spec.isLoaded() || APP_ENABLED.get();
    }

    public static synchronized void setAppEnabled(boolean enabled) {
        save(snapshot().withAppEnabled(enabled));
    }

    /** Apply all fields as a single operation. On write failure readers still see the previous settings. */
    public static synchronized void save(Settings selected) {
        var spec = UnifiedConfig.serverSpec();
        if (spec == null || !spec.isLoaded()) throw new IllegalStateException("World configuration is unavailable");
        Settings previous = snapshot();
        apply(selected);
        try {
            spec.save();
        } catch (RuntimeException error) {
            apply(previous);
            throw error;
        }
    }

    private static void apply(Settings settings) {
        APP_ENABLED.set(settings.appEnabled());
        FEE_ENABLED.set(settings.feeEnabled());
        PRICE.set(settings.priceCents());
        CHANGES.set(settings.maxChanges());
        SCAN.set(settings.maxScanCells());
        SCHEME.set(settings.maxSchemeCells());
        COMPRESSED.set(Math.toIntExact(settings.maxCompressedBytes() / MIB));
        DECODED.set(Math.toIntExact(settings.maxDecodedBytes() / MIB));
        RADIUS.set(settings.maxRadius());
    }

    /** World templates need not have been corrected by Forge yet. Ignore invalid values per field. */
    public static Settings readTemplate(UnmodifiableConfig config) {
        Object enabled = config.get(FEE_ENABLED.getPath());
        return new Settings(!(enabled instanceof Boolean flag) || flag,
                readBounded(config, PRICE, DEFAULT_PRICE_CENTS, MAX_PRICE_CENTS),
                (int) readBounded(config, CHANGES, DEFAULT_CHANGES, MAX_CHANGES),
                (int) readBounded(config, SCAN, DEFAULT_SCAN_CELLS, MAX_SCAN_CELLS),
                (int) readBounded(config, SCHEME, DEFAULT_SCHEME_CELLS, MAX_SCHEME_CELLS),
                readBounded(config, COMPRESSED, DEFAULT_COMPRESSED_MIB, MAX_COMPRESSED_MIB) * MIB,
                readBounded(config, DECODED, DEFAULT_DECODED_MIB, MAX_DECODED_MIB) * MIB,
                (int) readBounded(config, RADIUS, MAX_RADIUS, MAX_RADIUS),
                !Boolean.FALSE.equals(config.get(APP_ENABLED.getPath())));
    }

    private static long readBounded(UnmodifiableConfig config, ForgeConfigSpec.ConfigValue<?> value, long fallback, long max) {
        Object raw = config.get(value.getPath());
        if (raw instanceof Integer || raw instanceof Long) {
            long number = ((Number) raw).longValue();
            if (number >= 1 && number <= max) return number;
        }
        return fallback;
    }

    public static void writeTemplate(Config config, Settings settings) {
        config.set(APP_ENABLED.getPath(), settings.appEnabled());
        config.set(FEE_ENABLED.getPath(), settings.feeEnabled());
        config.set(PRICE.getPath(), settings.priceCents());
        config.set(CHANGES.getPath(), settings.maxChanges());
        config.set(SCAN.getPath(), settings.maxScanCells());
        config.set(SCHEME.getPath(), settings.maxSchemeCells());
        config.set(COMPRESSED.getPath(), Math.toIntExact(settings.maxCompressedBytes() / MIB));
        config.set(DECODED.getPath(), Math.toIntExact(settings.maxDecodedBytes() / MIB));
        config.set(RADIUS.getPath(), settings.maxRadius());
    }
}

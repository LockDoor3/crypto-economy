package com.sss.gambling;

import com.sss.cryptoeconomy.UnifiedConfig;
import java.util.List;
import net.minecraftforge.common.ForgeConfigSpec;

final class GamblingConfig {
    enum CasesSpeed {
        NORMAL(100), FAST(70), VERY_FAST(25);
        final int percent;
        CasesSpeed(int percent) { this.percent = percent; }
        int duration(int millis) { return Math.round(millis * percent / 100f); }
    }

    enum CasesQuality { LOW, NORMAL, HIGH }

    static final ForgeConfigSpec.IntValue RTP, MULTIPLIER, COOLDOWN;
    static final ForgeConfigSpec.LongValue MIN, MAX;
    static final ForgeConfigSpec.BooleanValue CRASH, ROULETTE, UPGRADER, MINES, CASES, SLOTS, LOTTERY, PLINKO;
    static final ForgeConfigSpec.BooleanValue LAPTOP_APP, PUBLIC_GUI;
    static final ForgeConfigSpec.BooleanValue RESULT_SOUNDS, CASES_SPIN_SOUND, FULLSCREEN_UI,NETHERITE_WIN_EFFECTS;
    static final ForgeConfigSpec.EnumValue<GamblingPalette> GUI_THEME;
    static final ForgeConfigSpec.EnumValue<CasesSpeed> CASES_SPEED;
    static final ForgeConfigSpec.EnumValue<CasesQuality> CASES_QUALITY;
    static final ForgeConfigSpec.IntValue RESULT_VOLUME, LOTTERY_TYPE, PLINKO_ROWS, PLINKO_DIFFICULTY;
    static final ForgeConfigSpec.IntValue ROULETTE_DURATION, UPGRADE_DURATION;
    static final ForgeConfigSpec.BooleanValue CRASH_AUTO, CASES_FAST, ROULETTE_FAST, UPGRADER_FAST;
    static final ForgeConfigSpec.IntValue CRASH_AUTO_TARGET;
    static final ForgeConfigSpec.BooleanValue SERVER_IMPORTED, CLIENT_IMPORTED;

    static {
        var b = UnifiedConfig.serverBuilder();
        RTP = b.comment("Return to player in basis points. 9500 means 95%.")
                .defineInRange("rtp", 9500, 100, GamblingRules.SCALE);
        MIN = b.defineInRange("minimumWager", 100L, 1, Long.MAX_VALUE);
        MAX = b.comment("0 disables the global wagering ceiling. Per-game arithmetic limits still apply.")
                .defineInRange("maximumWager", 1_000_000_000L, 0, Long.MAX_VALUE);
        MULTIPLIER = b.comment("Roulette payout cap in hundredths. 5000 means 50x.")
                .defineInRange("maximumMultiplier", 5000, 101, 10_000);
        COOLDOWN = b.comment("Minimum time between settlement and the next bet. Independent of visual animations.")
                .defineInRange("cooldownMillis", 100, 100, 60_000);
        LAPTOP_APP = b.comment("Show Gambling in the Crypto Economy laptop launcher. Commands are separate.")
                .define("laptopAppEnabled", true);
        CRASH = b.define("crashEnabled", true);
        ROULETTE = b.define("rouletteEnabled", true);
        UPGRADER = b.define("upgraderEnabled", true);
        MINES = b.define("minesweeperEnabled", true);
        CASES = b.define("casesEnabled", true);
        SLOTS = b.define("slotsEnabled", true);
        LOTTERY = b.define("lotteryEnabled", true);
        PLINKO = b.define("plinkoEnabled", true);
        PUBLIC_GUI = b.define("publicGuiCommand", false);
        SERVER_IMPORTED = b.comment("Whether legacy settings from pre-release builds have been imported.")
                .define("legacyImported", false);
        var client = UnifiedConfig.clientBuilder();
        GUI_THEME = client.comment("Color theme used by the Gambling interface.")
                .defineEnum("theme", GamblingPalette.GRAY);
        FULLSCREEN_UI = client.comment("Expand the Gambling window inside Minecraft.")
                .define("fullscreenUi", false);
        RESULT_SOUNDS = client.define("resultSounds", true);
        NETHERITE_WIN_EFFECTS=client.define("netheriteWinEffects",true);
        CASES_SPIN_SOUND = client.define("casesSpinSound", true);
        RESULT_VOLUME = client.defineInRange("resultVolume", 100, 0, 100);
        ROULETTE_DURATION = client.defineInRange("rouletteTenths", 20, 10, 30);
        UPGRADE_DURATION = client.defineInRange("upgraderTenths", 20, 10, 30);
        CASES_SPEED = client.defineEnum("casesAnimationSpeed", CasesSpeed.NORMAL);
        CASES_FAST = client.define("casesLightning", false);
        ROULETTE_FAST = client.define("rouletteLightning", false);
        UPGRADER_FAST = client.define("upgraderLightning", false);
        CASES_QUALITY = client.defineEnum("casesVisualEffects", CasesQuality.HIGH);
        PLINKO_ROWS = client.defineInRange("plinkoRows", PlinkoRules.DEFAULT_ROWS, PlinkoRules.MIN_ROWS, PlinkoRules.MAX_ROWS);
        PLINKO_DIFFICULTY = client.defineInRange("plinkoDifficulty", 0, 0, PlinkoRules.DIFFICULTIES - 1);
        LOTTERY_TYPE = client.defineInRange("lotteryType", 0, 0, 1);
        CRASH_AUTO = client.define("crashAutoCashout", false);
        CRASH_AUTO_TARGET = client.defineInRange("crashAutoTarget", 200, 101, GamblingRules.CRASH_MAX_MULTIPLIER);
        CLIENT_IMPORTED = client.comment("Whether legacy settings from pre-release builds have been imported.")
                .define("legacyImported", false);
    }

    /** Call during common bootstrap to populate both builders before they are built. */
    static void contribute() {}

    static void saveServer() { UnifiedConfig.serverSpec().save(); }
    static void saveClient() { UnifiedConfig.clientSpec().save(); }

    static List<ForgeConfigSpec.BooleanValue> gameToggles() {
        return List.of(CRASH, ROULETTE, UPGRADER, MINES, CASES, SLOTS, LOTTERY, PLINKO);
    }

    static boolean validWagerLimits(long min, long max) {
        return min >= 1 && (max == 0 || max >= min);
    }

    static void setWagerLimits(long min, long max) {
        if (!validWagerLimits(min, max)) throw new IllegalArgumentException("Invalid wagering limits");
        MIN.set(min);
        MAX.set(max);
    }

    static List<ForgeConfigSpec.ConfigValue<?>> serverValues() {
        return List.of(RTP, MIN, MAX, MULTIPLIER, COOLDOWN, CRASH, ROULETTE, UPGRADER, MINES);
    }

    static List<ForgeConfigSpec.ConfigValue<?>> clientValues() {
        return List.of(RESULT_SOUNDS, RESULT_VOLUME, ROULETTE_DURATION, UPGRADE_DURATION, CRASH_AUTO, CRASH_AUTO_TARGET);
    }

    static GamblingNetwork.Limits limits() {
        return new GamblingNetwork.Limits(RTP.get(), MIN.get(), MAX.get(),
                MULTIPLIER.get(), (CRASH.get() ? 1 : 0) | (ROULETTE.get() ? 2 : 0)
                        | (UPGRADER.get() ? 4 : 0) | (MINES.get() ? 8 : 0) | (CASES.get() ? 16 : 0) | (SLOTS.get() ? 32 : 0)
                        | (LOTTERY.get() ? 64 : 0) | (PLINKO.get() ? 128 : 0));
    }
}






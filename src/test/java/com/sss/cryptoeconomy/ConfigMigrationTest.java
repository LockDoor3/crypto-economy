package com.sss.cryptoeconomy;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import net.minecraftforge.common.ForgeConfigSpec;

/** Filesystem-only, no Forge start and no access to the user's config/game directories. */
public final class ConfigMigrationTest {
    private static final String CLIENT = "crypto_economy-client.toml";
    private static final String SERVER = "crypto_economy-server.toml";
    private static final String OLD_GAMES_SERVER = "projecte_gambling-server.toml";
    private static final String OLD_GAMES_CLIENT = "projecte_gambling-client.toml";
    private static final String OLD_MINING = "project_mining-server.toml";
    private static final String OLD_EXCHANGE = "projecte_crypto-server.toml";
    private static final String OLD_UI = "projecte_crypto-client-ui.json";
    private static final String ROLLBACK = "crypto-economy-config-rollback";
    private static final String UI_KEY = "exchangeUiPreferences";
    private static final String UI = "{\"coin\":\"BTC\"}";
    private static final Function<Path,String> CLIENT_READER = ignored -> UI;

    public static void main(String[] args) throws Exception {
        Path tmp = Files.createTempDirectory("crypto-economy-config-test-");
        try {
            serverPrecedence(tmp);
            clientPrecedence(tmp);
            miningUpgradeDefaults(tmp);
            malformedIsNotReplaced(tmp);
            missingInputsStayMissing(tmp);
            System.out.println("PASS: config precedence, per-world isolation, idempotency, exact archives, template fallback, malformed inputs");
        } finally {
            try (var all = Files.walk(tmp)) {
                for (Path own : all.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(own);
            }
        }
    }

    private static void serverPrecedence(Path tmp) throws IOException {
        var builder = new ForgeConfigSpec.Builder();
        builder.define("keep", true);
        builder.defineInRange("buffer", 10000, 1, 1000000000);
        builder.defineInRange("minimumWager", 100L, 1, Long.MAX_VALUE);
        builder.defineInRange("maximumWager", 1000L, 0, Long.MAX_VALUE);
        builder.push("market_data");
        builder.defineInRange("update", 1000, 1000, 10000);
        builder.define("enabled", true);
        builder.pop();
        var spec = builder.build();
        Path template = Files.createDirectories(tmp.resolve("game/template-overridden"));
        write(template, OLD_MINING, "buffer = 32100\n");
        write(template, OLD_EXCHANGE, "[market_data]\nupdate = 1250\nenabled = false\n");
        write(template, OLD_GAMES_SERVER, "minimumWager = 125\nmaximumWager = 7000000000000\n");
        ConfigMigration.migrateAt(template, null, true, "default-server", spec, CLIENT_READER);
        eq(32100, read(template.resolve(SERVER)).getInt("buffer"));
        eq(false, Files.exists(template.resolve(OLD_MINING)));
        eq("buffer = 32100\n", Files.readString(tmp.resolve("game").resolve(ROLLBACK)
                .resolve("default-server").resolve(OLD_MINING)));

        Path world1 = Files.createDirectories(tmp.resolve("world-A/serverconfig"));
        write(world1, SERVER, "# Keep my comments\nkeep = false\nminimumWager = 100\n");
        String actualWorldFile = "minimumWager = 200\nmaximumWager = 9000000000000\n";
        write(world1, OLD_GAMES_SERVER, actualWorldFile);
        write(world1, OLD_EXCHANGE, "[market_data]\nupdate = 2000\n");
        ConfigMigration.migrateAt(world1, template, true, "server", spec, CLIENT_READER);
        var actual = read(world1.resolve(SERVER));
        eq(false, actual.get("keep"));
        eq(100L, actual.getLong("minimumWager")); // Explicit canonical equal to default still beats old file.
        eq(9_000_000_000_000L, actual.getLong("maximumWager"));
        eq(2000, actual.getInt("market_data.update"));
        eq(false, actual.get("market_data.enabled")); // Missing world key fills from template.
        eq(32100, actual.getInt("buffer")); // No world mining file, so use prior pack template.
        check(Files.readString(world1.resolve(SERVER)).contains("Keep my comments"));
        Path archive = tmp.resolve("world-A").resolve("crypto_economy").resolve(ROLLBACK).resolve("server");
        eq(actualWorldFile, Files.readString(archive.resolve(OLD_GAMES_SERVER)));
        byte[] before = Files.readAllBytes(world1.resolve(SERVER));
        long archived;
        try (var files = Files.list(archive)) { archived = files.count(); }
        ConfigMigration.migrateAt(world1, template, true, "server", spec, CLIENT_READER);
        check(Arrays.equals(before, Files.readAllBytes(world1.resolve(SERVER))));
        try (var files = Files.list(archive)) { eq(archived, files.count()); }

        Path world2 = Files.createDirectories(tmp.resolve("world-B/serverconfig"));
        write(world2, OLD_MINING, "buffer = 16100\n");
        ConfigMigration.migrateAt(world2, template, true, "server", spec, CLIENT_READER);
        eq(16100, read(world2.resolve(SERVER)).getInt("buffer"));
        eq(7_000_000_000_000L, read(world2.resolve(SERVER)).getLong("maximumWager"));
        eq(32100, read(world1.resolve(SERVER)).getInt("buffer"));
    }

    private static void miningUpgradeDefaults(Path tmp) throws IOException {
        var builder = new ForgeConfigSpec.Builder();
        builder.defineInRange("speedPercent", 2, 0, 10);
        builder.defineInRange("savingPercent", 2, 0, 10);
        builder.defineInRange("energyLimit", 16, 0, 16);
        builder.defineInRange("buffer", 25_000, 1, 1_000_000_000);
        builder.defineInRange("serverBufferBase", 10_000, 1, 1_000_000_000);
        builder.defineInRange("asicBuffer", 15_000, 1, 1_000_000_000);
        builder.defineInRange("miningUpgradeBalanceRevision", 1, 1, 1);
        var spec = builder.build();
        Path world = Files.createDirectories(tmp.resolve("mining-default/serverconfig"));
        write(world, SERVER, "speedPercent=1\nsavingPercent=1\nenergyLimit=64\nbuffer=10000\n");
        ConfigMigration.migrateAt(world, null, true, "server", spec, CLIENT_READER);
        var saved = read(world.resolve(SERVER));
        eq(2, saved.getInt("speedPercent"));
        eq(2, saved.getInt("savingPercent"));
        eq(16, saved.getInt("energyLimit"));
        eq(25_000, saved.getInt("buffer"));
        eq(10_000, saved.getInt("serverBufferBase"));
        eq(15_000, saved.getInt("asicBuffer"));
        var result=Files.readAllBytes(world.resolve(SERVER));
        ConfigMigration.migrateAt(world, null, true, "server", spec, CLIENT_READER);
        check(Arrays.equals(result, Files.readAllBytes(world.resolve(SERVER))));
        Path custom = Files.createDirectories(tmp.resolve("mining-custom/serverconfig"));
        write(custom, SERVER, "speedPercent=3\nsavingPercent=5\nenergyLimit=9\nbuffer=47000\n");
        ConfigMigration.migrateAt(custom, null, true, "server", spec, CLIENT_READER);
        var preserved = read(custom.resolve(SERVER));
        eq(3, preserved.getInt("speedPercent"));
        eq(5, preserved.getInt("savingPercent"));
        eq(9, preserved.getInt("energyLimit"));
        eq(47_000, preserved.getInt("buffer"));
        eq(47_000, preserved.getInt("serverBufferBase"));
    }

    private static void clientPrecedence(Path tmp) throws IOException {
        var builder = new ForgeConfigSpec.Builder();
        builder.define(UI_KEY, "");
        builder.define("fullscreenUi", false);
        var spec = builder.build();
        Path fresh = Files.createDirectories(tmp.resolve("first-client/config"));
        write(fresh, OLD_UI, UI);
        write(fresh, OLD_GAMES_CLIENT, "fullscreenUi = true\n");
        ConfigMigration.migrateAt(fresh, null, false, "client", spec, CLIENT_READER);
        eq(UI, read(fresh.resolve(CLIENT)).get(UI_KEY));
        eq(true, read(fresh.resolve(CLIENT)).get("fullscreenUi"));
        eq(UI, Files.readString(tmp.resolve("first-client").resolve(ROLLBACK).resolve("client").resolve(OLD_UI)));

        Path existing = Files.createDirectories(tmp.resolve("second-client/config"));
        write(existing, CLIENT, UI_KEY + " = \"\"\nfullscreenUi = false\n");
        write(existing, OLD_UI, UI);
        write(existing, OLD_GAMES_CLIENT, "fullscreenUi = true\n");
        byte[] original = Files.readAllBytes(existing.resolve(CLIENT));
        ConfigMigration.migrateAt(existing, null, false, "client", spec, CLIENT_READER);
        check(Arrays.equals(original, Files.readAllBytes(existing.resolve(CLIENT))));
        eq("", read(existing.resolve(CLIENT)).get(UI_KEY));
        eq(false, read(existing.resolve(CLIENT)).get("fullscreenUi"));
    }

    private static void malformedIsNotReplaced(Path tmp) throws IOException {
        var builder = new ForgeConfigSpec.Builder();
        builder.define(UI_KEY, "");
        builder.define("fullscreenUi", false);
        var spec = builder.build();
        Path dir = Files.createDirectories(tmp.resolve("bad-legacy/config"));
        write(dir, OLD_GAMES_CLIENT, "fullscreenUi = \"bad-type\"\n");
        write(dir, OLD_UI, "{ invalid");
        byte[] raw = Files.readAllBytes(dir.resolve(OLD_GAMES_CLIENT));
        ConfigMigration.migrateAt(dir, null, false, "client", spec, ignored -> null);
        check(Arrays.equals(raw, Files.readAllBytes(dir.resolve(OLD_GAMES_CLIENT))));
        eq("{ invalid", Files.readString(dir.resolve(OLD_UI)));
        eq(false, Files.exists(dir.resolve(CLIENT)));

        Path bad = Files.createDirectories(tmp.resolve("bad-canonical/config"));
        write(bad, CLIENT, "[bad");
        write(bad, OLD_GAMES_CLIENT, "fullscreenUi = true\n");
        try {
            ConfigMigration.migrateAt(bad, null, false, "client", spec, CLIENT_READER);
            throw new AssertionError("Malformed canonical silently replaced");
        } catch (com.electronwill.nightconfig.core.io.ParsingException ok) { /* source remains untouched */ }
        eq("[bad", Files.readString(bad.resolve(CLIENT)));
        eq("fullscreenUi = true\n", Files.readString(bad.resolve(OLD_GAMES_CLIENT)));
    }

    private static void missingInputsStayMissing(Path tmp) throws IOException {
        var builder = new ForgeConfigSpec.Builder();
        builder.define("keep", true);
        var spec = builder.build();
        Path missing = tmp.resolve("never-created");
        ConfigMigration.migrateAt(missing, null, true, "server", spec, CLIENT_READER);
        eq(false, Files.exists(missing));
        Path empty = Files.createDirectories(tmp.resolve("no-legacy/serverconfig"));
        ConfigMigration.migrateAt(empty, null, true, "server", spec, CLIENT_READER);
        eq(false, Files.exists(empty.resolve(SERVER)));
    }

    private static void write(Path dir, String file, String raw) throws IOException {
        Files.writeString(dir.resolve(file), raw);
    }

    private static CommentedConfig read(Path file) throws IOException {
        try (var reader = Files.newBufferedReader(file)) { return new TomlParser().parse(reader); }
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError("Configuration regression");
    }

    private static void eq(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError(expected + " != " + actual);
    }
}
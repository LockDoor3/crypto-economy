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
import net.neoforged.neoforge.common.ModConfigSpec;

/** Filesystem-only, no Forge start and no access to the user's config/game directories. */
public final class ConfigMigrationTest {
    private static final String CLIENT = "crypto_economy-client.toml";
    private static Path moved(Path dir,String name){return dir.resolve(UnifiedConfig.DIRECTORY).resolve(name);}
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
            layoutMigration(tmp);
            System.out.println("PASS: config precedence, per-world isolation, idempotency, exact archives, template fallback, malformed inputs");
        } finally {
            try (var all = Files.walk(tmp)) {
                for (Path own : all.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(own);
            }
        }
    }

    private static void serverPrecedence(Path tmp) throws IOException {
        var builder = new ModConfigSpec.Builder();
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
        eq(32100, read(moved(template,SERVER)).getInt("buffer"));
        eq(true, Files.exists(template.resolve(OLD_MINING)));
        eq("buffer = 32100\n", Files.readString(template.resolve(OLD_MINING)));

        Path world1 = Files.createDirectories(tmp.resolve("world-A/serverconfig"));
        write(world1, SERVER, "# Keep my comments\nkeep = false\nminimumWager = 100\n");
        String actualWorldFile = "minimumWager = 200\nmaximumWager = 9000000000000\n";
        write(world1, OLD_GAMES_SERVER, actualWorldFile);
        write(world1, OLD_EXCHANGE, "[market_data]\nupdate = 2000\n");
        ConfigMigration.migrateAt(world1, template, true, "server", spec, CLIENT_READER);
        var actual = read(moved(world1,SERVER));
        eq(false, actual.get("keep"));
        eq(100L, actual.getLong("minimumWager")); // Explicit canonical equal to default still beats old file.
        eq(9_000_000_000_000L, actual.getLong("maximumWager"));
        eq(2000, actual.getInt("market_data.update"));
        eq(false, actual.get("market_data.enabled")); // Missing world key fills from template.
        eq(32100, actual.getInt("buffer")); // No world mining file, so use prior pack template.
        check(Files.readString(moved(world1,SERVER)).contains("Keep my comments"));
        Path archive = world1.resolve("crypto_economy").resolve(ROLLBACK).resolve("server");
        eq(actualWorldFile, Files.readString(world1.resolve(OLD_GAMES_SERVER)));
        byte[] before = Files.readAllBytes(moved(world1,SERVER));
        long archived;
        try (var files = Files.list(archive)) { archived = files.count(); }
        ConfigMigration.migrateAt(world1, template, true, "server", spec, CLIENT_READER);
        check(Arrays.equals(before, Files.readAllBytes(moved(world1,SERVER))));
        try (var files = Files.list(archive)) { eq(archived, files.count()); }

        Path world2 = Files.createDirectories(tmp.resolve("world-B/serverconfig"));
        write(world2, OLD_MINING, "buffer = 16100\n");
        ConfigMigration.migrateAt(world2, template, true, "server", spec, CLIENT_READER);
        eq(16100, read(moved(world2,SERVER)).getInt("buffer"));
        eq(7_000_000_000_000L, read(moved(world2,SERVER)).getLong("maximumWager"));
        eq(32100, read(moved(world1,SERVER)).getInt("buffer"));
    }

    private static void miningUpgradeDefaults(Path tmp) throws IOException {
        var builder = new ModConfigSpec.Builder();
        builder.defineInRange("speedPercent", 2, 0, 10);
        builder.defineInRange("savingPercent", 2, 0, 10);
        builder.defineInRange("energyLimit", 16, 0, 16);
        builder.defineInRange("buffer", 25_000, 1, 1_000_000_000);
        builder.defineInRange("serverBufferBase", 10_000, 1, 1_000_000_000);
        builder.defineInRange("asicBuffer", 15_000, 1, 1_000_000_000);
        builder.defineInRange("miningUpgradeBalanceRevision", 1, 1, 1);
        builder.defineInRange("miningBatteryCapacityRevision", 1, 1, 1);
        var spec = builder.build();
        Path world = Files.createDirectories(tmp.resolve("mining-default/serverconfig"));
        write(world, SERVER, "speedPercent=1\nsavingPercent=1\nenergyLimit=64\nbuffer=10000\n");
        ConfigMigration.migrateAt(world, null, true, "server", spec, CLIENT_READER);
        var saved = read(moved(world,SERVER));
        eq(2, saved.getInt("speedPercent"));
        eq(2, saved.getInt("savingPercent"));
        eq(16, saved.getInt("energyLimit"));
        eq(35_000, saved.getInt("buffer"));
        eq(150_000, saved.getInt("serverBufferBase"));
        eq(20_000, saved.getInt("asicBuffer"));
        eq(1,saved.getInt("miningBatteryCapacityRevision"));
        var result=Files.readAllBytes(moved(world,SERVER));
        ConfigMigration.migrateAt(world, null, true, "server", spec, CLIENT_READER);
        check(Arrays.equals(result, Files.readAllBytes(moved(world,SERVER))));
        Path custom = Files.createDirectories(tmp.resolve("mining-custom/serverconfig"));
        write(custom, SERVER, "speedPercent=3\nsavingPercent=5\nenergyLimit=9\nbuffer=47000\n");
        ConfigMigration.migrateAt(custom, null, true, "server", spec, CLIENT_READER);
        var preserved = read(moved(custom,SERVER));
        eq(3, preserved.getInt("speedPercent"));
        eq(5, preserved.getInt("savingPercent"));
        eq(9, preserved.getInt("energyLimit"));
        eq(47_000, preserved.getInt("buffer"));
        eq(141_000, preserved.getInt("serverBufferBase"));
        Path defaults=Files.createDirectories(tmp.resolve("battery-defaults/serverconfig"));
        write(defaults,SERVER,"miningUpgradeBalanceRevision=1\nbuffer=25000\nserverBufferBase=10000\nasicBuffer=15000\n");
        ConfigMigration.migrateAt(defaults,null,true,"server",spec,CLIENT_READER);
        var defaultsNew=read(moved(defaults,SERVER));
        eq(35_000,defaultsNew.getInt("buffer"));eq(150_000,defaultsNew.getInt("serverBufferBase"));eq(20_000,defaultsNew.getInt("asicBuffer"));
        // Later administrator-set direct values (even equal to old defaults) are untouched.
        Files.writeString(moved(defaults,SERVER),"miningUpgradeBalanceRevision=1\nminingBatteryCapacityRevision=1\nbuffer=25000\nserverBufferBase=10000\nasicBuffer=15000\n");
        var explicit=Files.readAllBytes(moved(defaults,SERVER));
        ConfigMigration.migrateAt(defaults,null,true,"server",spec,CLIENT_READER);
        check(Arrays.equals(explicit,Files.readAllBytes(moved(defaults,SERVER))));
        Path customLarge=Files.createDirectories(tmp.resolve("battery-custom/serverconfig"));
        write(customLarge,SERVER,"miningUpgradeBalanceRevision=1\nbuffer=55555\nserverBufferBase=900000000\nasicBuffer=77777\n");
        ConfigMigration.migrateAt(customLarge,null,true,"server",spec,CLIENT_READER);
        var preservedCustom=read(moved(customLarge,SERVER));
        eq(55_555,preservedCustom.getInt("buffer"));eq(Integer.MAX_VALUE,preservedCustom.getInt("serverBufferBase"));eq(77_777,preservedCustom.getInt("asicBuffer"));
        Path global=Files.createDirectories(tmp.resolve("battery-global/config"));
        write(global,SERVER,"miningUpgradeBalanceRevision=1\nbuffer=25000\nserverBufferBase=10000\nasicBuffer=15000\n");
        ConfigMigration.migrateLayout(global,true,"global-server",spec);
        ConfigMigration.migrateGlobalMiningBatteryFile(global,"global-server",spec);
        var globalNew=read(moved(global,SERVER));
        eq(35_000,globalNew.getInt("buffer"));eq(150_000,globalNew.getInt("serverBufferBase"));eq(20_000,globalNew.getInt("asicBuffer"));
        var globalBytes=Files.readAllBytes(moved(global,SERVER));
        ConfigMigration.migrateGlobalMiningBatteryFile(global,"global-server",spec);
        check(Arrays.equals(globalBytes,Files.readAllBytes(moved(global,SERVER))));
    }

    private static void clientPrecedence(Path tmp) throws IOException {
        var builder = new ModConfigSpec.Builder();
        builder.define(UI_KEY, "");
        builder.define("fullscreenUi", false);
        var spec = builder.build();
        Path fresh = Files.createDirectories(tmp.resolve("first-client/config"));
        write(fresh, OLD_UI, UI);
        write(fresh, OLD_GAMES_CLIENT, "fullscreenUi = true\n");
        ConfigMigration.migrateAt(fresh, null, false, "client", spec, CLIENT_READER);
        eq(UI, read(moved(fresh,CLIENT)).get(UI_KEY));
        eq(true, read(moved(fresh,CLIENT)).get("fullscreenUi"));
        eq(UI, Files.readString(fresh.resolve(OLD_UI)));

        Path existing = Files.createDirectories(tmp.resolve("second-client/config"));
        write(existing, CLIENT, UI_KEY + " = \"\"\nfullscreenUi = false\n");
        write(existing, OLD_UI, UI);
        write(existing, OLD_GAMES_CLIENT, "fullscreenUi = true\n");
        byte[] original = Files.readAllBytes(existing.resolve(CLIENT));
        ConfigMigration.migrateAt(existing, null, false, "client", spec, CLIENT_READER);
        check(Arrays.equals(original, Files.readAllBytes(moved(existing,CLIENT))));
        eq("", read(moved(existing,CLIENT)).get(UI_KEY));
        eq(false, read(moved(existing,CLIENT)).get("fullscreenUi"));
    }

    private static void malformedIsNotReplaced(Path tmp) throws IOException {
        var builder = new ModConfigSpec.Builder();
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
        eq(false, Files.exists(moved(dir,CLIENT)));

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
        var builder = new ModConfigSpec.Builder();
        builder.define("keep", true);
        var spec = builder.build();
        Path missing = tmp.resolve("never-created");
        ConfigMigration.migrateAt(missing, null, true, "server", spec, CLIENT_READER);
        eq(false, Files.exists(missing));
        Path empty = Files.createDirectories(tmp.resolve("no-legacy/serverconfig"));
        ConfigMigration.migrateAt(empty, null, true, "server", spec, CLIENT_READER);
        eq(false, Files.exists(moved(empty,SERVER)));
    }

    private static void layoutMigration(Path tmp)throws Exception {
        var builder=new ModConfigSpec.Builder();builder.define("keep",true);builder.defineInRange("count",1,1,100);var spec=builder.build();
        Path dir=Files.createDirectories(tmp.resolve("layout/config"));
        String raw="# keep bytes, not rewritten\nkeep=false\ncount=7\n";
        write(dir,CLIENT,raw);write(dir,"crypto_economy-client-1.toml.bak","old backup");
        write(dir,"projecte_gambling-client.toml","keep=true\n");write(dir,"other-client.toml","other=1\n");
        ConfigMigration.migrateLayout(dir,false,"client",spec);
        eq(raw,Files.readString(moved(dir,CLIENT)));eq(false,Files.exists(dir.resolve(CLIENT)));
        eq("old backup",Files.readString(moved(dir,"crypto_economy-client-1.toml.bak")));
        eq("other=1\n",Files.readString(dir.resolve("other-client.toml")));
        eq("keep=true\n",Files.readString(dir.resolve("projecte_gambling-client.toml")));
        ConfigMigration.migrateLayout(dir,false,"client",spec);
        eq(raw,Files.readString(moved(dir,CLIENT)));
        // Existing nested values win, missing accepted values fill from the flat canonical file; both originals backed up.
        write(moved(dir,""),SERVER,"keep=false\n");write(dir,SERVER,"keep=true\ncount=9\n");
        ConfigMigration.migrateLayout(dir,true,"global-server",spec);
        eq(false,read(moved(dir,SERVER)).get("keep"));eq(9,read(moved(dir,SERVER)).getInt("count"));
        eq("keep=true\ncount=9\n",Files.readString(moved(dir,ROLLBACK+"/global-server/"+SERVER)));
        var archives=moved(dir,ROLLBACK+"/global-server");try(var files=Files.list(archives)){eq(2L,files.count());}
        var conflict=Files.createDirectories(tmp.resolve("conflict/config"));write(conflict,UnifiedConfig.DIRECTORY,"not a directory");write(conflict,CLIENT,raw);
        try{ConfigMigration.migrateLayout(conflict,false,"client",spec);throw new AssertionError("unsafe directory accepted");}catch(IOException expected){}
        eq(raw,Files.readString(conflict.resolve(CLIENT)));eq("not a directory",Files.readString(conflict.resolve(UnifiedConfig.DIRECTORY)));
        // A symlink may not be creatable for standard Windows users. Where available, reject and preserve both paths.
        var linkBase=Files.createDirectories(tmp.resolve("link/config"));var elsewhere=Files.createDirectories(tmp.resolve("link-target"));
        boolean linked=false;try{Files.createSymbolicLink(linkBase.resolve(UnifiedConfig.DIRECTORY),elsewhere);linked=true;}catch(IOException|UnsupportedOperationException denied){}
        if(linked){write(linkBase,CLIENT,raw);try{ConfigMigration.migrateLayout(linkBase,false,"client",spec);throw new AssertionError("symlink accepted");}catch(IOException expected){}eq(raw,Files.readString(linkBase.resolve(CLIENT)));try(var files=Files.list(elsewhere)){eq(0L,files.count());}}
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
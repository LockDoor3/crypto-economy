package com.sss.cryptoeconomy;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;
import com.mojang.logging.LogUtils;
import com.sss.cryptoexchange.ExchangeConfig;
import com.sss.cryptoexchange.CryptoExchange;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringWriter;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;
import static java.nio.file.StandardOpenOption.WRITE;

/** Translates legacy path layouts before Forge reads, fills, and saves the unified specs. */
public final class ConfigMigration {
    private static final Logger LOG = LogUtils.getLogger();
    private static final int MAX_TOML_BYTES = 1_048_576;
    private static final LevelResource SERVER_CONFIG = new LevelResource("serverconfig");
    private static final String ROLLBACK = "crypto-economy-config-rollback";
    private static final String EXCHANGE_UI = "projecte_crypto-client-ui.json";
    private static final List<String> CLIENT_INPUT = List.of("projecte_gambling-client.toml");
    private static final List<String> SERVER_INPUT = List.of(
            "project_mining-server.toml", "projecte_crypto-server.toml", "projecte_gambling-server.toml");
    private static final Function<Path,String> UI_READER = CryptoExchange::legacyUiPreferences;

    private ConfigMigration() {}

    /** Mod construction precedes Forge's CLIENT config load. Migrate templates on both physical sides. */
    public static void migrateTemplates() {
        var templates = templateDirectory();
        run(templates, null, true, "default-server", UnifiedConfig.serverSpec());
        run(templates, null, false, "default-client", UnifiedConfig.clientSpec());
        // NeoForge 1.21.1 loads the instance SERVER config by default; a world file overrides it.
        // Move only our unified file here, not legacy files of other mods.
        prepareLayout(FMLPaths.CONFIGDIR.get(), true, "global-server", UnifiedConfig.serverSpec());
        try { migrateGlobalMiningBatteryFile(FMLPaths.CONFIGDIR.get(), "global-server", UnifiedConfig.serverSpec()); }
        catch (IOException | RuntimeException fault) {
            LOG.warn("Could not migrate global mining battery settings; original config retained",fault);
        }
        if (FMLEnvironment.getDist() == Dist.CLIENT)
            run(FMLPaths.CONFIGDIR.get(), templates, false, "client", UnifiedConfig.clientSpec());
    }

    /** Called at the head of Forge's shared integrated/dedicated server config loading hook. */
    public static void beforeServerConfigLoad(MinecraftServer server) {
        // Move old world data (including old config rollback archives) before a new archive can be written.
        try { WorldDataPaths.prepare(server.getWorldPath(LevelResource.ROOT),net.neoforged.fml.ModList.get()::isLoaded); }
        catch (IOException failure) {
            throw new java.io.UncheckedIOException("Cannot safely prepare Crypto Economy world data", failure);
        }
        run(server.getWorldPath(SERVER_CONFIG), templateDirectory(), true, "server", UnifiedConfig.serverSpec());
    }

    private static Path templateDirectory() {
        return FMLPaths.GAMEDIR.get().resolve(FMLConfig.getConfigValue(FMLConfig.ConfigValue.DEFAULT_CONFIG_PATH));
    }

    private static void prepareLayout(Path directory, boolean server, String scope, ModConfigSpec spec) {
        try { migrateLayout(directory, server, scope, spec); }
        catch (IOException | RuntimeException fault) {
            // Fail closed rather than let the loader create defaults over unresolved/symlinked settings.
            throw new IllegalStateException("Cannot safely migrate Crypto Economy " + scope + " config in " + directory, fault);
        }
    }

    private static void run(Path directory, Path template, boolean server, String scope, ModConfigSpec spec) {
        prepareLayout(directory, server, scope, spec);
        try {
            migratePrepared(directory, template, server, scope, spec, UI_READER);
        } catch (IOException | RuntimeException fault) {
            LOG.warn("Could not migrate Crypto Economy {} config in {}; legacy inputs were not replaced",
                    scope, directory, fault);
        }
    }

    /** Do not follow symlinks or junctions, including redirected nested directories. */
    private static void checkDirectory(Path dir) throws IOException {
        if (Files.notExists(dir, NOFOLLOW_LINKS)) return;
        if (!Files.isDirectory(dir, NOFOLLOW_LINKS) || Files.isSymbolicLink(dir))
            throw new IOException("Not a safe config directory: " + dir);
        Path parent=dir.getParent();
        if (parent!=null && !dir.toRealPath().equals(parent.toRealPath().resolve(dir.getFileName())))
            throw new IOException("Redirected config directory: " + dir);
    }

    public static Path safeConfigDirectory(Path root) throws IOException {
        Path dir=root.toAbsolutePath().normalize();
        checkDirectory(dir);
        Path nested=dir.resolve(UnifiedConfig.DIRECTORY);
        checkDirectory(nested);
        return nested;
    }

    private static void regularOrMissing(Path path) throws IOException {
        if (!Files.notExists(path,NOFOLLOW_LINKS) && !Files.isRegularFile(path,NOFOLLOW_LINKS))
            throw new IOException("Not a regular Crypto Economy config file: " + path);
    }

    /** Relocate only exact unified config names and NeoForge-generated backups. No default file is created here. */
    static void migrateLayout(Path root, boolean server, String scope, ModConfigSpec spec) throws IOException {
        Path dir=root.toAbsolutePath().normalize();
        Path targetDir=safeConfigDirectory(dir);
        if (Files.notExists(dir,NOFOLLOW_LINKS)) return;
        String fileName=Path.of(server?UnifiedConfig.SERVER_FILE:UnifiedConfig.CLIENT_FILE).getFileName().toString();
        Path flat=dir.resolve(fileName), target=targetDir.resolve(fileName);
        regularOrMissing(flat);regularOrMissing(target);
        byte[] source=readOptional(flat), destination=readOptional(target);
        if(source!=null) {
            // Parse before moving. Malformed old settings remain recoverable in the original path.
            CommentedConfig old=parse(source);
            Files.createDirectories(targetDir);checkDirectory(targetDir);
            if(destination==null) {
                // A same-volume move without REPLACE_EXISTING retains every byte and cannot clobber a winner.
                if(!Arrays.equals(source,readOptional(flat)))throw new IOException("Source config changed while migrating");
                Files.move(flat,target);
                if(!Arrays.equals(source,readOptional(target)))throw new IOException("Moved config did not verify");
            } else {
                CommentedConfig merged=parse(destination);
                if(fillMissing(merged,accepted(old,spec))) {
                    Path backup=rollbackDir(dir,scope).resolve("before-layout-"+UUID.randomUUID()+"-"+fileName);
                    Files.write(backup,destination,java.nio.file.StandardOpenOption.CREATE_NEW,WRITE);
                    commit(target,destination,merged);
                }
                if(!Arrays.equals(source,readOptional(flat)))throw new IOException("Source config changed while archiving");
                archive(flat,rollbackDir(dir,scope));
            }
        }
        // NeoForge backup filenames: crypto_economy-client-1.toml.bak, etc. Do not touch other mods.
        String prefix=fileName.substring(0,fileName.length()-5);
        var backupName=java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(prefix)+"-[0-9]+\\.toml\\.bak");
        if(Files.isDirectory(targetDir,NOFOLLOW_LINKS))try(var files=Files.list(targetDir)) {
            for(Path existing:files.filter(p->backupName.matcher(p.getFileName().toString()).matches()).toList())regularOrMissing(existing);
        }
        try(var files=Files.list(dir)) {
            for(Path old:files.filter(p->backupName.matcher(p.getFileName().toString()).matches()).toList()) {
                if(!Files.isRegularFile(old,NOFOLLOW_LINKS))continue;
                Files.createDirectories(targetDir);checkDirectory(targetDir);
                Path next=targetDir.resolve(old.getFileName());
                if(Files.exists(next,NOFOLLOW_LINKS))archive(old,rollbackDir(dir,scope));
                else Files.move(old,next);
            }
        }
    }

    private static void archive(Path source,Path archive) throws IOException {
        Path preserved=archive.resolve(source.getFileName());
        if(Files.exists(preserved,NOFOLLOW_LINKS))preserved=archive.resolve(UUID.randomUUID()+"-"+source.getFileName());
        Files.move(source,preserved);
    }

    private static boolean legacyOwnerLoaded(String file) {
        String id=file.startsWith("projecte_gambling")?"projecte_gambling":file.startsWith("projecte_crypto")?"projecte_crypto":"project_mining";
        var mods=net.neoforged.fml.ModList.get();
        return mods!=null && mods.isLoaded(id);
    }

    private record Leaf(List<String> path, Object value, String comment) {}

    /** Package-private, pure filesystem entry point for isolated fixture tests. */
    static void migrateAt(Path directory, Path template, boolean server, String scope,
                         ModConfigSpec spec, Function<Path,String> uiReader) throws IOException {
        migrateLayout(directory,server,scope,spec);
        migratePrepared(directory,template,server,scope,spec,uiReader);
    }

    private static void migratePrepared(Path directory, Path template, boolean server, String scope,
                         ModConfigSpec spec, Function<Path,String> uiReader) throws IOException {
        final String fileName = server ? UnifiedConfig.SERVER_FILE : UnifiedConfig.CLIENT_FILE;
        Path dir = directory.toAbsolutePath().normalize();
        if (!Files.exists(dir, NOFOLLOW_LINKS)) return; // No old inputs; let Forge create/copy defaults.
        if (!Files.isDirectory(dir, NOFOLLOW_LINKS)) throw new IOException("Not a config directory: " + dir);
        Path targetDir=safeConfigDirectory(dir);
        Path file = dir.resolve(fileName);
        final byte[] original = readOptional(file);
        CommentedConfig result = original == null ? CommentedConfig.inMemory() : parse(original);
        boolean changed = false;

        // Separate old mods may still be installed or disabled. Runtime migration never moves their files.
        for (String legacyName : server ? SERVER_INPUT : CLIENT_INPUT) {
            if(legacyOwnerLoaded(legacyName))continue;
            Path legacy = dir.resolve(legacyName);
            try {
                byte[] contents = readOptional(legacy);
                if (contents == null) continue;
                List<Leaf> valid = accepted(parse(contents), spec);
                if (valid.isEmpty()) continue; // An unsupported file is not ours to archive.
                changed |= fillMissing(result, valid);
            } catch (IOException | RuntimeException fault) {
                LOG.warn("Leaving unreadable or invalid legacy config {} untouched", legacy, fault);
            }
        }

        if (!server && !legacyOwnerLoaded(EXCHANGE_UI)) {
            Path legacyUi = dir.resolve(EXCHANGE_UI);
            if (Files.isRegularFile(legacyUi, NOFOLLOW_LINKS)) {
                try {
                    String savedUi = uiReader.apply(legacyUi);
                    if (savedUi != null) {
                        var key = List.of(ExchangeConfig.UI_PREFERENCES_KEY);
                        if (!(spec.getSpec().get(key) instanceof ModConfigSpec.ValueSpec valueSpec)
                                || !valueSpec.test(savedUi)) throw new IOException("Legacy exchange UI key is not valid");
                        changed |= fillMissing(result, List.of(new Leaf(key, savedUi, null)));
                    }
                } catch (IOException | RuntimeException fault) {
                    LOG.warn("Leaving unreadable or invalid legacy exchange UI config {} untouched", legacyUi, fault);
                }
            }
        }

        if (original == null && !changed) return; // Forge owns default-file creation (and template copy).
        if (server) {
            changed |= migrateMiningUpgradeDefaults(result, spec);
            changed |= migrateMiningBatteryDefaults(result, spec);
        }
        if (template != null) {
            Path fallback = template.toAbsolutePath().normalize().resolve(fileName);
            if (!file.equals(fallback)) {
                try {
                    byte[] contents = readOptional(fallback);
                    if (contents != null) changed |= fillMissing(result, accepted(parse(contents), spec));
                } catch (IOException | RuntimeException fault) {
                    LOG.warn("Leaving invalid Crypto Economy default template {} untouched", fallback, fault);
                }
            }
        }

        // If a valid canonical file already had all affected values, it is the verified commit.
        // Do not repeatedly rewrite its contents just because a legacy neighbor exists.
        if (changed) {
            Files.createDirectories(targetDir);checkDirectory(targetDir);
            if (original != null) {
                Path backup = rollbackDir(dir, scope).resolve("before-migration-" + UUID.randomUUID() + "-" + file.getFileName());
                Files.write(backup, original, java.nio.file.StandardOpenOption.CREATE_NEW, WRITE);
            }
            commit(file, original, result);
        }
        // Legacy source files are intentionally left exactly where they were. A separate mod
        // may be disabled now but re-enabled later; canonical values win any repeat migration.
    }

    static boolean migrateMiningUpgradeDefaults(CommentedConfig config, ModConfigSpec spec) {
        var revision = List.of("miningUpgradeBalanceRevision");
        if (!(spec.getSpec().get(revision) instanceof ModConfigSpec.ValueSpec) || config.contains(revision)) return false;
        for (String key : List.of("speedPercent", "savingPercent")) {
            var path = List.of(key);
            if (Integer.valueOf(1).equals(config.get(path))) config.set(path, 2);
        }
        var limit = List.of("energyLimit");
        if (config.get(limit) instanceof Number n && n.intValue() > 16) config.set(limit, 16);
        var buffer = List.of("buffer");
        var otherBuffer = List.of("serverBufferBase");
        var asic = List.of("asicBuffer");
        if (!config.contains(asic)) config.set(asic, 15_000);
        if (config.get(buffer) instanceof Integer old && old >= 1 && old <= 1_000_000_000) {
            if (!config.contains(otherBuffer)) config.set(otherBuffer, old);
            if (old == 10_000) config.set(buffer, 25_000);
        }
        config.set(revision, 1);
        return true;
    }
    static boolean migrateMiningBatteryDefaults(CommentedConfig config, ModConfigSpec spec) {
        var revision=List.of("miningBatteryCapacityRevision");
        if (!(spec.getSpec().get(revision) instanceof ModConfigSpec.ValueSpec)
                || Integer.valueOf(1).equals(config.get(revision))) return false;
        // First migrate existing defaults. Missing entries may still inherit custom template values.
        if (Integer.valueOf(25_000).equals(config.get("buffer"))) config.set("buffer",35_000);
        if (Integer.valueOf(15_000).equals(config.get("asicBuffer"))) config.set("asicBuffer",20_000);
        if (config.get("serverBufferBase") instanceof Integer old && old>=1 && old<=1_000_000_000) {
            // Previously this field described a base, not the actual battery. Preserve the old
            // nominal x3/minimum for deliberately customized values; default gets the new size.
            config.set("serverBufferBase",old==10_000?150_000:(int)Math.min(Integer.MAX_VALUE,Math.max(100_000L,3L*old)));
        }
        config.set(revision,1);
        return true;
    }
    // NeoForge can load a global SERVER/SYNCED TOML without a world's serverconfig.
    // Use the same safe, backup-first migration for that exact unified file, without
    // importing unrelated legacy global settings or default templates here.
    static void migrateGlobalMiningBatteryFile(Path directory, String scope, ModConfigSpec spec) throws IOException {
        var dir=directory.toAbsolutePath().normalize();
        safeConfigDirectory(dir);
        var file=dir.resolve(UnifiedConfig.SERVER_FILE);
        var original=readOptional(file);
        if(original==null)return;
        var result=parse(original);
        boolean changed=migrateMiningUpgradeDefaults(result,spec);
        changed|=migrateMiningBatteryDefaults(result,spec);
        if(!changed)return;
        var backup=rollbackDir(dir,scope).resolve("before-migration-"+UUID.randomUUID()+"-"+file.getFileName());
        Files.write(backup,original,java.nio.file.StandardOpenOption.CREATE_NEW,WRITE);
        commit(file,original,result);
    }
    private static Path rollbackDir(Path dir, String scope) throws IOException {
        var nested=safeConfigDirectory(dir);
        Files.createDirectories(nested);checkDirectory(nested);
        var root=nested.resolve(ROLLBACK);
        checkDirectory(root);Files.createDirectories(root);checkDirectory(root);
        Path backup=root.resolve(scope);
        checkDirectory(backup);Files.createDirectories(backup);checkDirectory(backup);
        return backup;
    }

    private static byte[] readOptional(Path file) throws IOException {
        if (Files.notExists(file, NOFOLLOW_LINKS)) return null;
        if (!Files.isRegularFile(file, NOFOLLOW_LINKS)) throw new IOException("Not a regular config file: " + file);
        try (var in = Files.newInputStream(file, NOFOLLOW_LINKS)) {
            byte[] data = in.readNBytes(MAX_TOML_BYTES + 1);
            if (data.length > MAX_TOML_BYTES) throw new IOException("Config file exceeds size limit: " + file);
            return data;
        }
    }

    private static CommentedConfig parse(byte[] bytes) {
        return new TomlParser().parse(new InputStreamReader(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8.newDecoder()));
    }

    private static List<Leaf> accepted(CommentedConfig source, ModConfigSpec spec) throws IOException {
        var found = new ArrayList<Leaf>();
        collect(source, source, spec.getSpec(), List.of(), found);
        return found;
    }

    private static void collect(CommentedConfig source, UnmodifiableConfig group, UnmodifiableConfig schema,
                                List<String> prefix, List<Leaf> into) throws IOException {
        if (prefix.size() > 32) throw new IOException("Config nesting exceeds migration limit");
        for (var entry : group.valueMap().entrySet()) {
            var path = new ArrayList<>(prefix);
            path.add(entry.getKey());
            Object data = entry.getValue();
            Object rule = schema.get(path);
            if (rule instanceof ModConfigSpec.ValueSpec valueSpec) {
                if (!valueSpec.test(data)) throw new IOException("Config value outside current spec at " + path);
                into.add(new Leaf(List.copyOf(path), data, source.getComment(path)));
            } else if (rule instanceof UnmodifiableConfig) {
                if (!(data instanceof UnmodifiableConfig sub)) throw new IOException("Expected config table at " + path);
                collect(source, sub, schema, path, into);
            }
        }
    }

    private static boolean fillMissing(CommentedConfig target, List<Leaf> values) {
        boolean changed = false;
        for (var value : values) {
            if (target.contains(value.path())) continue; // Explicit canonical wins, even canonical default/blank values.
            boolean blocked = false;
            for (int i = 1; i < value.path().size(); i++) {
                List<String> parent = value.path().subList(0, i);
                if (target.contains(parent) && !(target.get(parent) instanceof UnmodifiableConfig)) {
                    blocked = true;
                    break;
                }
            }
            if (blocked) continue; // Never replace a canonical scalar with a legacy table.
            target.set(value.path(), value.value());
            if (value.comment() != null) target.setComment(value.path(), value.comment());
            changed = true;
        }
        return changed;
    }

    private static void commit(Path target, byte[] original, CommentedConfig intended) throws IOException {
        var text = new StringWriter();
        new TomlWriter().write(intended, text);
        byte[] bytes = text.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_TOML_BYTES) throw new IOException("Merged config exceeds size limit");
        Path staged = Files.createTempFile(target.getParent(), ".crypto-economy-config-", ".tmp");
        try {
            Files.write(staged, bytes, WRITE);
            try (var channel = FileChannel.open(staged, WRITE)) { channel.force(true); }
            if (!intended.equals(parse(readOptional(staged)))) throw new IOException("Migration TOML did not round-trip");
            if (!Arrays.equals(original, readOptional(target))) throw new IOException("Canonical config changed while migrating");
            try {
                if (original == null) Files.move(staged, target, ATOMIC_MOVE);
                else Files.move(staged, target, ATOMIC_MOVE, REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                // Refuse to replace an existing canonical config if the provider cannot commit atomically.
                if (original != null) throw unsupported;
                Files.move(staged, target);
            }
            if (!Arrays.equals(bytes, readOptional(target))) throw new IOException("Committed config did not verify");
        } finally {
            Files.deleteIfExists(staged);
        }
    }
}
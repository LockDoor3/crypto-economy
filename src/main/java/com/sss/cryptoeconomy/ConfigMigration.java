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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.loading.FMLConfig;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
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
        if (FMLEnvironment.dist == Dist.CLIENT)
            run(FMLPaths.CONFIGDIR.get(), templates, false, "client", UnifiedConfig.clientSpec());
    }

    /** Called at the head of Forge's shared integrated/dedicated server config loading hook. */
    public static void beforeServerConfigLoad(MinecraftServer server) {
        // Move old world data (including old config rollback archives) before a new archive can be written.
        try { WorldDataPaths.prepare(server.getWorldPath(LevelResource.ROOT),net.minecraftforge.fml.ModList.get()::isLoaded); }
        catch (IOException failure) {
            throw new java.io.UncheckedIOException("Cannot safely prepare Crypto Economy world data", failure);
        }
        run(server.getWorldPath(SERVER_CONFIG), templateDirectory(), true, "server", UnifiedConfig.serverSpec());
    }

    private static Path templateDirectory() {
        return FMLPaths.GAMEDIR.get().resolve(FMLConfig.getConfigValue(FMLConfig.ConfigValue.DEFAULT_CONFIG_PATH));
    }

    private static void run(Path directory, Path template, boolean server, String scope, ForgeConfigSpec spec) {
        try {
            migrateAt(directory, template, server, scope, spec, UI_READER);
        } catch (IOException | RuntimeException fault) {
            LOG.warn("Could not migrate Crypto Economy {} config in {}; legacy inputs were not replaced",
                    scope, directory, fault);
        }
    }

    private record Leaf(List<String> path, Object value, String comment) {}

    /** Package-private, pure filesystem entry point for isolated fixture tests. */
    static void migrateAt(Path directory, Path template, boolean server, String scope,
                         ForgeConfigSpec spec, Function<Path,String> uiReader) throws IOException {
        final String fileName = server ? UnifiedConfig.SERVER_FILE : UnifiedConfig.CLIENT_FILE;
        Path dir = directory.toAbsolutePath().normalize();
        if (!Files.exists(dir, NOFOLLOW_LINKS)) return; // No old inputs; let Forge create/copy defaults.
        if (!Files.isDirectory(dir, NOFOLLOW_LINKS)) throw new IOException("Not a config directory: " + dir);
        Path file = dir.resolve(fileName);
        final byte[] original = readOptional(file);
        CommentedConfig result = original == null ? CommentedConfig.inMemory() : parse(original);
        var legacyToArchive = new ArrayList<Path>();
        boolean changed = false;

        for (String legacyName : server ? SERVER_INPUT : CLIENT_INPUT) {
            Path legacy = dir.resolve(legacyName);
            try {
                byte[] contents = readOptional(legacy);
                if (contents == null) continue;
                List<Leaf> valid = accepted(parse(contents), spec);
                if (valid.isEmpty()) continue; // An unsupported file is not ours to archive.
                changed |= fillMissing(result, valid);
                legacyToArchive.add(legacy);
            } catch (IOException | RuntimeException fault) {
                LOG.warn("Leaving unreadable or invalid legacy config {} untouched", legacy, fault);
            }
        }

        if (!server) {
            Path legacyUi = dir.resolve(EXCHANGE_UI);
            if (Files.isRegularFile(legacyUi, NOFOLLOW_LINKS)) {
                try {
                    String savedUi = uiReader.apply(legacyUi);
                    if (savedUi != null) {
                        var key = List.of(ExchangeConfig.UI_PREFERENCES_KEY);
                        if (!(spec.getSpec().get(key) instanceof ForgeConfigSpec.ValueSpec valueSpec)
                                || !valueSpec.test(savedUi)) throw new IOException("Legacy exchange UI key is not valid");
                        changed |= fillMissing(result, List.of(new Leaf(key, savedUi, null)));
                        legacyToArchive.add(legacyUi);
                    }
                } catch (IOException | RuntimeException fault) {
                    LOG.warn("Leaving unreadable or invalid legacy exchange UI config {} untouched", legacyUi, fault);
                }
            }
        }

        if (original == null && !changed) return; // Forge owns default-file creation (and template copy).
        if (server) changed |= migrateMiningUpgradeDefaults(result, spec);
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
            commit(file, original, result);
            if (original != null) {
                Path backup = rollbackDir(dir, scope).resolve("before-migration-" + UUID.randomUUID() + "-" + fileName);
                Files.write(backup, original, java.nio.file.StandardOpenOption.CREATE_NEW, WRITE);
            }
        } else if (!legacyToArchive.isEmpty() && !Arrays.equals(original, readOptional(file))) {
            throw new IOException("Canonical config changed before legacy archive: " + file);
        }
        if (!legacyToArchive.isEmpty()) {
            Path archive = rollbackDir(dir, scope);
            for (Path legacy : legacyToArchive) {
                Path preserved = archive.resolve(legacy.getFileName());
                if (Files.exists(preserved, NOFOLLOW_LINKS))
                    preserved = archive.resolve(UUID.randomUUID() + "-" + legacy.getFileName());
                Files.move(legacy, preserved); // Move intact to rollback; never replace an older backup.
            }
            LOG.info("Migrated {} legacy Crypto Economy {} file(s) to {}", legacyToArchive.size(), scope, file);
        }
    }

    static boolean migrateMiningUpgradeDefaults(CommentedConfig config, ForgeConfigSpec spec) {
        var revision = List.of("miningUpgradeBalanceRevision");
        if (!(spec.getSpec().get(revision) instanceof ForgeConfigSpec.ValueSpec) || config.contains(revision)) return false;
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
    private static Path rollbackDir(Path dir, String scope) throws IOException {
        var parent = "server".equals(scope) ? WorldDataPaths.directory(dir.getParent()) : dir.getParent();
        var root = parent.resolve(ROLLBACK);
        Path backup = root.resolve(scope);
        if (Files.isSymbolicLink(parent) || Files.isSymbolicLink(root) || Files.isSymbolicLink(backup))
            throw new IOException("Refusing to use symbolic-link rollback directory " + backup);
        return Files.createDirectories(backup);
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

    private static List<Leaf> accepted(CommentedConfig source, ForgeConfigSpec spec) throws IOException {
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
            if (rule instanceof ForgeConfigSpec.ValueSpec valueSpec) {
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
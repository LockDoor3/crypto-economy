package com.sss.gambling;

import com.electronwill.nightconfig.core.Config;
import com.sss.cryptoeconomy.UnifiedConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Objects;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import org.slf4j.Logger;

final class LegacyMigration {
    static final String OLD_ID = "projecte_casino";
    private static final Logger LOG = LogUtils.getLogger();

    static void load(ModConfigEvent.Loading event) {
        ModConfig config = event.getConfig();
        if (!GamblingApp.LEGACY_ID.equals(config.getModId())) return;
        boolean server = config.getType() == ModConfig.Type.SERVER;
        var marker = server ? GamblingConfig.SERVER_IMPORTED : GamblingConfig.CLIENT_IMPORTED;
        if (marker.get()) return;
        var old = config.getFullPath().resolveSibling(OLD_ID + (server ? "-server.toml" : "-client.toml"));
        if (!Files.isRegularFile(old)) return;
        try (var reader = Files.newBufferedReader(old)) {
            Config source = new TomlParser().parse(reader);
            var spec = server ? UnifiedConfig.serverSpec() : UnifiedConfig.clientSpec();
            var values = server ? GamblingConfig.serverValues() : GamblingConfig.clientValues();
            for (var value : values) importValue(spec, source, value);
            marker.set(true);
            spec.save();
            LOG.info("Imported legacy Gambling {} settings", config.getType());
        } catch (IOException | RuntimeException e) {
            LOG.warn("Could not import legacy Gambling settings from {}", old.getFileName(), e);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> void importValue(ForgeConfigSpec spec, Config source, ForgeConfigSpec.ConfigValue<T> value) {
        if (!Objects.equals(value.get(), value.getDefault())) return;
        Object candidate = source.get(value.getPath());
        if (candidate == null) return;
        ForgeConfigSpec.ValueSpec definition = spec.getSpec().get(value.getPath());
        if (!definition.test(candidate)) return;
        if (value.getDefault() instanceof Long && candidate instanceof Number number) {
            candidate = number.longValue();
        } else if (value.getDefault() instanceof Integer && candidate instanceof Number number) {
            candidate = number.intValue();
        }
        if (value.getDefault().getClass().isInstance(candidate)) value.set((T) candidate);
    }

    private LegacyMigration() {}
}

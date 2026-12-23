package com.sss.cryptoeconomy;

import com.electronwill.nightconfig.core.CommentedConfig;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLConfig;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforgespi.language.IModInfo;

import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.locks.ReentrantLock;

/** Test-only standalone binding of the actual NeoForge sealed LoadedConfig implementation.
 * Real ConfigValue, validation, cache reload, and (when requested) ConfigTracker TOML writes are
 * exercised. No mod loader/game world is started; the fixture container owns no event listeners. */
public final class PortConfigFixture {
    private PortConfigFixture() {}

    public static void bind(ModConfigSpec spec, CommentedConfig data) {
        bind(spec, data, null);
    }

    public static void bind(ModConfigSpec spec, CommentedConfig data, Path path) {
        try {
            // File saves initialize FML's ConfigTracker; point it only at a disposable test directory.
            if (path != null && FMLPaths.GAMEDIR.get() == null) {
                FMLPaths.loadAbsolutePaths(Files.createTempDirectory("eco-port-config-framework-"));
                FMLConfig.load();
            }
            IModInfo info = (IModInfo) Proxy.newProxyInstance(IModInfo.class.getClassLoader(),
                    new Class<?>[]{IModInfo.class}, (proxy, method, args) -> {
                if (method.getName().equals("getModId")) return "crypto_economy_config_fixture";
                throw new UnsupportedOperationException("Unexpected test mod metadata: " + method.getName());
            });
            ModContainer owner = new ModContainer(info) {
                @Override public IEventBus getEventBus() { return null; }
            };
            var configConstructor = ModConfig.class.getDeclaredConstructor(ModConfig.Type.class,
                    IConfigSpec.class, ModContainer.class, String.class, ReentrantLock.class);
            configConstructor.setAccessible(true);
            ModConfig config = configConstructor.newInstance(ModConfig.Type.CLIENT, spec, owner,
                    path == null ? "fixture.toml" : path.getFileName().toString(), new ReentrantLock());
            var loadedClass = Class.forName("net.neoforged.fml.config.LoadedConfig");
            var loadedConstructor = loadedClass.getDeclaredConstructor(CommentedConfig.class, Path.class, ModConfig.class);
            loadedConstructor.setAccessible(true);
            var loaded = (IConfigSpec.ILoadedConfig) loadedConstructor.newInstance(data, path, config);
            var loadedField = ModConfig.class.getDeclaredField("loadedConfig");
            loadedField.setAccessible(true);
            loadedField.set(config, loaded);
            spec.acceptConfig(loaded);
        } catch (ReflectiveOperationException | java.io.IOException failure) {
            throw new IllegalStateException("Cannot bind NeoForge test configuration", failure);
        }
    }
}

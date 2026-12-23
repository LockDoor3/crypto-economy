package com.sss.cryptoeconomy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public final class ConfigLayoutGameTest {
    @GameTest(template="empty",batch="realty_config_layout",timeoutTicks=300)
    public static void nativeConfigPath(GameTestHelper h)throws Exception {
        var field=ConfigTracker.class.getDeclaredField("fileMap");field.setAccessible(true);
        var configs=(Map<?,?>)field.get(ConfigTracker.INSTANCE);
        var server=(ModConfig)configs.get(UnifiedConfig.SERVER_FILE);
        h.assertTrue(server!=null && server.getSpec()==UnifiedConfig.serverSpec(),"Native registered server config");
        boolean world=Boolean.getBoolean("eco.fixture.worldConfigOverride");
        Path base=world?h.getLevel().getServer().getWorldPath(new LevelResource("serverconfig")):FMLPaths.CONFIGDIR.get();
        Path target=base.resolve(UnifiedConfig.SERVER_FILE).toAbsolutePath().normalize();
        h.assertTrue(target.equals(server.getFullPath().toAbsolutePath().normalize()),"Expected actual native config path "+target+" got "+server.getFullPath());
        h.assertTrue(Files.isRegularFile(target)&&!Files.exists(base.resolve(Path.of(UnifiedConfig.SERVER_FILE).getFileName())),"Canonical nested path exists without flat duplicate");
        h.assertTrue(!com.sss.cryptoexchange.ExchangeConfig.LIVE_CRYPTO.get(),"Fixture stays offline");
        if(world)h.assertTrue(RealtyAccessSettings.snapshot().maxSchemeCells()==4_999_999,"Existing world override setting preserved and actually loaded");
        h.succeed();
    }
}

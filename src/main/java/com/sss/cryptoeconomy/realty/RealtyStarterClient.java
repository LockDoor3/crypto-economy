package com.sss.cryptoeconomy.realty;

import com.mojang.logging.LogUtils;
import com.sss.cryptoeconomy.CryptoEconomy;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.loading.FMLPaths;

/** Local-only starter catalog seeding, before the player can open the laptop. */
@EventBusSubscriber(modid=CryptoEconomy.ID, bus=EventBusSubscriber.Bus.MOD, value=Dist.CLIENT)
public final class RealtyStarterClient {
    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        try {
            RealtyStarterSchematics.install(FMLPaths.GAMEDIR.get());
        } catch (java.io.IOException | SecurityException ex) {
            LogUtils.getLogger().warn("Could not install the optional starter schematic catalog", ex);
        }
    }
}
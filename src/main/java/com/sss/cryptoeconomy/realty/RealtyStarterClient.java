package com.sss.cryptoeconomy.realty;

import com.mojang.logging.LogUtils;
import com.sss.cryptoeconomy.CryptoEconomy;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraftforge.fml.loading.FMLPaths;

/** Local-only starter catalog seeding, before the player can open the laptop. */
@Mod.EventBusSubscriber(modid=CryptoEconomy.ID, bus=Mod.EventBusSubscriber.Bus.MOD, value=Dist.CLIENT)
public final class RealtyStarterClient {
    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        try {
            RealtyStarterSchematics.install(FMLPaths.GAMEDIR.get());
        } catch (java.io.IOException | SecurityException ex) {
            LogUtils.getLogger().warn("Could not install the optional starter schematic catalog", ex);
        }
    }
}
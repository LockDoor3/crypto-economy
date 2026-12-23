package com.sss.cryptoexchange.client;

import com.sss.cryptoeconomy.CryptoEconomy;
import com.sss.cryptoexchange.economy.ExchangeMenu;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = CryptoEconomy.ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ExchangeEntry {
    private ExchangeEntry() {}

    @SubscribeEvent
    public static void register(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(ExchangeMenu.TYPE.get(), ExchangeScreen::new));
    }
}
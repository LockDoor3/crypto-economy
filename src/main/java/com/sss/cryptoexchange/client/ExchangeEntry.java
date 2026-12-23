package com.sss.cryptoexchange.client;

import com.sss.cryptoeconomy.CryptoEconomy;
import com.sss.cryptoexchange.economy.ExchangeMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = CryptoEconomy.ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ExchangeEntry {
    private ExchangeEntry() {}

    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(ExchangeMenu.TYPE.get(), ExchangeScreen::new);
    }
}
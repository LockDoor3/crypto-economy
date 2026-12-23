package com.sss.cryptoeconomy;

import com.mojang.logging.LogUtils;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

/** Server-side price lifecycle. RecipeManager and bound tags are authoritative. */
@net.neoforged.fml.common.EventBusSubscriber(modid=CryptoEconomy.ID,bus=net.neoforged.fml.common.EventBusSubscriber.Bus.GAME)
public final class ShopPriceLifecycle {
    private ShopPriceLifecycle(){}

    @SubscribeEvent
    public static void onWorldStarted(ServerStartedEvent event){
        ShopPriceOverrides.reload(event.getServer());
        var prices=RecipePrices.refresh(event.getServer());
        LogUtils.getLogger().info("Crypto Economy priced {} items from the loaded world recipes",prices.size());
    }

    @SubscribeEvent
    public static void onDataSync(OnDatapackSyncEvent event){
        var server=event.getPlayerList().getServer();
        if(event.getPlayer()!=null){
            RecipePrices.unitPrices(server);
            return;
        }
        ShopPriceOverrides.reload(server);
        var prices=RecipePrices.refresh(server);
        // Immutable offer sessions must close, and outside inventory tooltips must request a fresh snapshot.
        ShopWire.invalidatePricesAfterManualChange(server);
        LogUtils.getLogger().info("Crypto Economy repriced {} items after datapack reload",prices.size());
    }
}

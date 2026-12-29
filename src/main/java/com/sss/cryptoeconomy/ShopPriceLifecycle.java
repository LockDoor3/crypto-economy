package com.sss.cryptoeconomy;

import com.mojang.logging.LogUtils;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Server-side price lifecycle. RecipeManager and bound tags are authoritative. */
@Mod.EventBusSubscriber(modid=CryptoEconomy.ID,bus=Mod.EventBusSubscriber.Bus.FORGE)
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
        for(var player:event.getPlayerList().getPlayers()){
            // A shop session has immutable price/offer IDs; close it rather than trade on obsolete quotes.
            if(player.containerMenu instanceof LaptopMenu menu&&menu.shop)player.closeContainer();
            ShopWire.invalidatePriceSnapshot(player);
        }
        LogUtils.getLogger().info("Crypto Economy repriced {} items after datapack reload",prices.size());
    }
}

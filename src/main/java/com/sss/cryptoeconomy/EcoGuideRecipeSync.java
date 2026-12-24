package com.sss.cryptoeconomy;

import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;

/** Request only ordinary recipe families rendered by the in-game guide, through NeoForge's native sync. */
@EventBusSubscriber(modid=CryptoEconomy.ID)
final class EcoGuideRecipeSync {
    private EcoGuideRecipeSync() {}
    @SubscribeEvent public static void onRecipes(OnDatapackSyncEvent event) {
        event.sendRecipes(RecipeType.CRAFTING, RecipeType.SMELTING, RecipeType.BLASTING,
                RecipeType.SMOKING, RecipeType.CAMPFIRE_COOKING);
    }
}

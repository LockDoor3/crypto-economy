package com.sss.cryptoeconomy;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;

/** Server-side bridge from the shared configuration card to the market entities. */
public final class MarketConfigurationCard {
    public static final String TAG="MarketConfiguration";
    private MarketConfigurationCard(){}

    public static boolean isMarket(BlockState state){return state.getBlock() instanceof MarketInterfaceBlock;}

    public static Component description(ItemStack card){
        var settings=MarketCardData.read(card.getTagElement(TAG));
        return settings==null?null:Component.translatable(settings.advanced()
                ?"block.crypto_economy.advanced_market_interface":"block.crypto_economy.market_interface");
    }

    /** Returns true only when replacing the card payload with settings from this market. */
    public static boolean interact(ServerPlayer player,BlockPos pos,ItemStack card){
        if(player.isSpectator()||!(player.serverLevel().getBlockEntity(pos) instanceof MarketInterfaceEntity market))return false;
        if(!market.isOwner(player)){
            tell(player,Component.translatable("crypto_economy.market.owner_only"));
            return false;
        }
        if(player.isShiftKeyDown()){
            card.addTagElement(TAG,market.cardSnapshot().encode());
            return true;
        }

        var payload=card.getTagElement(TAG);
        var settings=MarketCardData.read(payload);
        if(settings==null){
            tell(player,Component.translatable(payload!=null?"crypto_mining.config_invalid":card.getTag()==null
                    ||!card.getTag().contains("MiningConfiguration")?"crypto_mining.configuration_card.empty":
                    "crypto_mining.configuration_card.incompatible"));
            return false;
        }
        if(market.hasPendingTrade()){
            tell(player,Component.translatableWithFallback("crypto_economy.market.card_busy",
                    "Wait for the market's pending trade to finish."));
            return false;
        }
        ItemStack sample=ItemStack.EMPTY;
        if(!settings.sample().isEmpty()){
            var item=ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(settings.sample()));
            if(item==null||item==Items.AIR){
                tell(player,Component.translatable("crypto_mining.config_invalid"));
                return false;
            }
            sample=new ItemStack(item);
        }
        if(!market.applyCard(settings,sample)){
            tell(player,Component.translatableWithFallback("crypto_economy.market.card_unavailable",
                    "This sample must be researched and available in the shop."));
            return false;
        }
        tell(player,Component.translatable("crypto_mining.configuration_card.applied"));
        return false;
    }

    private static void tell(ServerPlayer player,Component text){player.displayClientMessage(text,true);}
}

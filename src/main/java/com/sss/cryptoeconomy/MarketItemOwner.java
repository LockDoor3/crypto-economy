package com.sss.cryptoeconomy;

import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Cosmetic owner of the last placed market block. Never a source of placement authority. */
@Mod.EventBusSubscriber(modid=CryptoEconomy.ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.FORGE)
public final class MarketItemOwner {
    static final String TAG="CryptoEconomyMarketLastOwner";
    private MarketItemOwner(){}
    private static String marketId(ItemStack stack){
        if(stack==null||stack.isEmpty()||!(stack.getItem() instanceof BlockItem))return "";
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id==null?"":id.toString();
    }
    private static boolean market(ItemStack stack){
        return switch(marketId(stack)){
            case "crypto_economy:market_interface","crypto_economy:advanced_market_interface","crypto_economy:me_market_interface"->true;
            default->false;
        };
    }
    private static boolean nameValid(String name){return name!=null&&name.matches("[A-Za-z0-9_]{1,16}");}
    static void remember(ItemStack stack,UUID owner,String name){
        if(owner==null||!market(stack))return;
        var data=new CompoundTag();
        data.putUUID("Id",owner);
        data.putString("Name",nameValid(name)?name:"");
        // Not BLOCK_ENTITY_DATA/BlockEntityTag: cannot restore a previous owner, machine UUID,
        // inventories, receipts or trading settings, and does not change item placement semantics.
        stack.getOrCreateTag().put(TAG,data);
    }
    private static CompoundTag tag(ItemStack stack){
        return stack.getTag();
    }
    static boolean valid(ItemStack stack,String key,Tag value){
        if(!TAG.equals(key)||!market(stack)||!(value instanceof CompoundTag data)||data.size()!=2
                ||!data.hasUUID("Id")||!data.contains("Name",Tag.TAG_STRING))return false;
        String name=data.getString("Name");
        return name.isEmpty()||nameValid(name);
    }
    static void append(ItemStack stack,Consumer<Component> out){
        if(!market(stack))return;
        var tag=tag(stack);
        if(tag==null||!valid(stack,TAG,tag.get(TAG)))return;
        CompoundTag data=(CompoundTag)tag.get(TAG);String name=data.getString("Name");
        Component label=(name.isEmpty()?Component.translatable("crypto_economy.market.owner_unknown"):Component.literal(name))
                .withStyle(ChatFormatting.GREEN);
        out.accept(Component.translatable("crypto_economy.market.owner_label",label).withStyle(ChatFormatting.GRAY));
    }
    /** Compare against an unowned catalogue sample without mutating or laundering real goods.
      * All non-cosmetic tags, damage and components remain untouched and must still match. */
    static ItemStack without(ItemStack stack){
        if(!market(stack))return stack;
        var tag=tag(stack);
        if(tag==null||!valid(stack,TAG,tag.get(TAG)))return stack;
        var copy=stack.copy();
        var clean=copy.getTag();
        clean.remove(TAG);
        if(clean.isEmpty())copy.setTag(null);
        return copy;
    }
    static boolean matchesCanonical(ItemStack actual,ItemStack canonical){
        return ItemStack.isSameItemSameTags(without(actual),canonical);
    }
    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event){
        // The newer ME block supplies its tooltip through its own item class.
        String id=marketId(event.getItemStack());
        if(id.equals("crypto_economy:market_interface")||id.equals("crypto_economy:advanced_market_interface"))
            append(event.getItemStack(),event.getToolTip()::add);
    }
}

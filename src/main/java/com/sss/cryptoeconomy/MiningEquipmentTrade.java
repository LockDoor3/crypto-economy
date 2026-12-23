package com.sss.cryptoeconomy;

import com.sss.mining.MiningIds;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;

/** Availability of NEW shop trades only. A change never rewrites prices, research or outstanding receipts. */
public final class MiningEquipmentTrade {
    private MiningEquipmentTrade(){}
    static boolean equipment(ResourceLocation id){
        return id!=null&&MiningIds.ID.equals(id.getNamespace())&&MiningIds.miningItemPath(id.getPath());
    }
    public static boolean blocked(Item item){
        return item!=null&&equipment(BuiltInRegistries.ITEM.getKey(item))&&!MiningPayoutSettings.enabled();
    }
    public static boolean blocked(ItemStack stack){
        return stack!=null&&!stack.isEmpty()&&blocked(stack.getItem());
    }
}

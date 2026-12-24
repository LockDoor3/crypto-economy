package com.sss.cryptoeconomy;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Exact postconditions for this transaction's native player save. These are never used
 * as a heuristic for replaying an older transaction against a later inventory. */
final class ShopPurchaseEvidence implements Predicate<CompoundTag> {
    private final net.minecraft.core.HolderLookup.Provider registries;
    ShopPurchaseEvidence(net.minecraft.core.HolderLookup.Provider registries){this.registries=registries;}
    private final Map<Integer,CompoundTag> slots=new HashMap<>();
    private boolean checkDeposit;
    private CompoundTag expectedDeposit;
    private String studied;
    ShopPurchaseEvidence slot(int index,ItemStack result){
        if(index<0||index>=36||slots.containsKey(index))throw new IllegalArgumentException("Invalid shop delivery slot");
        slots.put(index,snapshot(result));
        return this;
    }
    ShopPurchaseEvidence deposit(ItemStack result){checkDeposit=true;expectedDeposit=snapshot(result);return this;}
    ShopPurchaseEvidence study(String item){studied=java.util.Objects.requireNonNull(item);return this;}
    private CompoundTag snapshot(ItemStack stack){return stack.isEmpty()?null:PortItemStacks.save(registries,stack);}

    @Override public boolean test(CompoundTag root){
        if(root==null||(slots.isEmpty()&&studied==null)||!(root.get("Inventory") instanceof ListTag items)
                ||(!PortNbt.listOf(items,Tag.TAG_COMPOUND)))return false;
        var seen=new HashSet<Integer>();
        for(int i=0;i<items.size();i++){
            var entry=items.getCompoundOrEmpty(i);
            if(!com.sss.cryptoeconomy.PortNbt.contains(entry,"Slot",Tag.TAG_BYTE))return false;
            int index=Byte.toUnsignedInt(entry.getByteOr("Slot", (byte)0));
            if(index>=36)return false;
            if(!slots.containsKey(index))continue;
            if(!seen.add(index))return false;
            var bytes=entry.copy();bytes.remove("Slot");
            if(!bytes.equals(slots.get(index)))return false;
        }
        for(var expected:slots.entrySet())if(expected.getValue()!=null&&!seen.contains(expected.getKey()))return false;
        if(studied!=null||checkDeposit){
            var personal=root.getCompoundOrEmpty("NeoForgeData").getCompoundOrEmpty(Player.PERSISTED_NBT_TAG);
            if(studied!=null){
                var known=personal.getCompoundOrEmpty(CryptoEconomy.ID+"_studied_items");
                if(!com.sss.cryptoeconomy.PortNbt.contains(known,studied,Tag.TAG_BYTE)||!known.getBooleanOr(studied, false))return false;
            }
            if(checkDeposit){
                String key=CryptoEconomy.ID+"_shop_deposit";
                if(personal.contains(key)&&!com.sss.cryptoeconomy.PortNbt.contains(personal,key,Tag.TAG_COMPOUND))return false;
                var stored=personal.getCompoundOrEmpty(key).get("Stack");
                if(!java.util.Objects.equals(expectedDeposit,stored))return false;
            }
        }
        return true;
    }
}

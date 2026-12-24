package com.sss.cryptoeconomy;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.ItemStackWithSlot;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.player.Inventory;

/** Native 26.3 item encoding shared by custody receipts and save proofs. */
public final class PortItemStacks {
    private PortItemStacks() {}
    public static CompoundTag save(HolderLookup.Provider lookup,ItemStack stack){
        var tag=ItemStack.OPTIONAL_CODEC.encodeStart(lookup.createSerializationContext(NbtOps.INSTANCE),stack).getOrThrow();
        if(!(tag instanceof CompoundTag value))throw new IllegalStateException("Item must encode to a compound");
        return value;
    }
    public static ItemStack load(HolderLookup.Provider lookup,CompoundTag tag){
        return ItemStack.OPTIONAL_CODEC.parse(lookup.createSerializationContext(NbtOps.INSTANCE),tag).result().orElse(ItemStack.EMPTY);
    }
    public static ListTag inventory(HolderLookup.Provider lookup,Inventory inventory){
        // Encode actual native inventory entries using exactly Vanilla's codec; never synthesize counts/IDs.
        ListTag result=new ListTag();
        for(int i=0;i<inventory.getNonEquipmentItems().size();i++){
            var stack=inventory.getItem(i);
            if(!stack.isEmpty())result.add(ItemStackWithSlot.CODEC.encodeStart(lookup.createSerializationContext(NbtOps.INSTANCE),new ItemStackWithSlot(i,stack)).getOrThrow());
        }
        return result;
    }
}

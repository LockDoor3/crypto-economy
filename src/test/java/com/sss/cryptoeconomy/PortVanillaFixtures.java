package com.sss.cryptoeconomy;

import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.Enchantment;

/** Actual 1.21.1 stack codecs and real registry holders for offline tests. */
final class PortVanillaFixtures {
    private static HolderLookup.Provider dynamic;
    static void prepareOfflineLoader(){
        if(net.neoforged.fml.loading.LoadingModList.get()==null)
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.List.of(),java.util.Map.of());
    }
    static HolderLookup.Provider lookup(){return dynamic!=null?dynamic:RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);}
    static Holder<Enchantment> enchant(ResourceKey<Enchantment> key){
        if(dynamic==null)dynamic=VanillaRegistries.createLookup();
        return dynamic.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }
    static void custom(ItemStack stack, Consumer<CompoundTag> edit){CustomData.update(DataComponents.CUSTOM_DATA,stack,edit);}
    static CompoundTag saved(ItemStack stack){return (CompoundTag)stack.save(lookup(),new CompoundTag());}
    /** Inventory.save requires a live player in 1.21.1. Use real saved stacks with vanilla's identical slot numbering, no fake player. */
    static ListTag inventory(Inventory inv){
        var out=new ListTag();
        append(out,inv.items,0);append(out,inv.armor,100);append(out,inv.offhand,150);
        return out;
    }
    private static void append(ListTag out,java.util.List<ItemStack> slots,int offset){
        for(int i=0;i<slots.size();i++)if(!slots.get(i).isEmpty()){
            var tag=saved(slots.get(i));tag.putByte("Slot",(byte)(i+offset));out.add(tag);
        }
    }
}

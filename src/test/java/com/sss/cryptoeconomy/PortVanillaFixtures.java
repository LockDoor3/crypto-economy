package com.sss.cryptoeconomy;

import java.util.function.Consumer;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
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

/** Actual 26.3 stack codecs and real registry holders inside an isolated FML fixture. */
final class PortVanillaFixtures {
    private static HolderLookup.Provider dynamic;
    static void prepareOfflineLoader(){
        // FML 12 requires its genuine launch context; do not install fabricated global loader state.
        if(net.neoforged.fml.loading.FMLLoader.getCurrentOrNull()==null)
            throw new IllegalStateException("Registry-dependent tests require the isolated NeoForge test launch");
    }
    static void ensureBootstrapped(){
        prepareOfflineLoader(); SharedConstants.tryDetectVersion(); Bootstrap.bootStrap();
    }
    static void useRegistryLookup(HolderLookup.Provider access){dynamic=access;}
    static HolderLookup.Provider lookup(){return dynamic!=null?dynamic:RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);}
    static Holder<Enchantment> enchant(ResourceKey<Enchantment> key){
        if(dynamic==null)dynamic=VanillaRegistries.createWorldLookup();
        return dynamic.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }
    static void custom(ItemStack stack, Consumer<CompoundTag> edit){CustomData.update(DataComponents.CUSTOM_DATA,stack,edit);}
    static CompoundTag saved(ItemStack stack){return PortItemStacks.save(lookup(),stack);}
    /** Native 26.3 player Inventory list excludes separately saved armor/offhand equipment. */
    static ListTag inventory(Inventory inv){return PortItemStacks.inventory(lookup(),inv);}
}

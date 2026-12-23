package com.sss.cryptoeconomy.mixin;

import com.sss.mining.MiningSaveIds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ItemStack.class)
public abstract class MiningItemIdMixin {
    @ModifyVariable(method = "parse", at = @At("HEAD"), argsOnly = true, ordinal = 0, remap = false, require = 1)
    private static net.minecraft.nbt.Tag cryptoEconomy$migrate(net.minecraft.nbt.Tag data) {
        return data instanceof CompoundTag tag ? MiningSaveIds.item(tag) : data;
    }
}

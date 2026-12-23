package com.sss.cryptoeconomy.mixin;

import com.sss.mining.MiningSaveIds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(BlockEntity.class)
public abstract class MiningBlockEntityIdMixin {
    @ModifyVariable(method = {"loadStatic", "m_155241_"}, at = @At("HEAD"), argsOnly = true, ordinal = 0, remap = false, require = 1)
    private static CompoundTag cryptoEconomy$migrate(CompoundTag data) {
        return MiningSaveIds.blockEntity(data);
    }
}

package com.sss.cryptoeconomy.mixin;

import com.sss.mining.MiningSaveIds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(SerializableChunkData.class)
public abstract class MiningChunkIdMixin {
    @ModifyVariable(method = "parse", at = @At("HEAD"), argsOnly = true, ordinal = 0, remap = false, require = 1)
    private static CompoundTag cryptoEconomy$migrate(CompoundTag data) {
        return MiningSaveIds.chunk(data);
    }
}

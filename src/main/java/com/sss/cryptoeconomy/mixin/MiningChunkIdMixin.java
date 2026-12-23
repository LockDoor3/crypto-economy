package com.sss.cryptoeconomy.mixin;

import com.sss.mining.MiningSaveIds;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ChunkSerializer.class)
public abstract class MiningChunkIdMixin {
    @ModifyVariable(method = {"read", "m_188230_"}, at = @At("HEAD"), argsOnly = true, ordinal = 0, remap = false, require = 1)
    private static CompoundTag cryptoEconomy$migrate(CompoundTag data) {
        return MiningSaveIds.chunk(data);
    }
}

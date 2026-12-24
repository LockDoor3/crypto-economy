package com.sss.mining;

import com.sss.cryptoeconomy.PortNbt;

import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import com.mojang.logging.LogUtils;

/** Exact ID migrations for vanilla NBT readers which do not use Forge remapping. */
public final class MiningSaveIds {
    private static final AtomicBoolean REPORTED = new AtomicBoolean();
    private MiningSaveIds() {}

    public static CompoundTag item(CompoundTag original) {
        String old = original.getStringOr("id","");
        return withId(original, old, MiningIds.canonicalSavedItemId(old));
    }

    public static CompoundTag blockEntity(CompoundTag original) {
        String old = original.getStringOr("id","");
        if (!(MiningIds.LEGACY_ID + ":basic_mining_rig").equals(old)) return original;
        if (REPORTED.compareAndSet(false, true)) LogUtils.getLogger().info("Migrating legacy Crypto Economy mining block entities");
        return withId(original, old, MiningIds.ID + ":basic_mining_rig");
    }

    private static CompoundTag withId(CompoundTag original, String old, String canonical) {
        if (old.equals(canonical)) return original;
        var copy = original.copy();
        copy.putString("id", canonical);
        return copy;
    }

    public static CompoundTag chunk(CompoundTag data) {
        var sections = PortNbt.list(data,"sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < sections.size(); i++) {
            var palette = PortNbt.list(sections.getCompoundOrEmpty(i).getCompoundOrEmpty("block_states"),"palette", Tag.TAG_COMPOUND);
            for (int j = 0; j < palette.size(); j++) {
                var state = palette.getCompoundOrEmpty(j);
                String key=state.contains("id")?"id":"Name";
                String name = state.getStringOr(key,"");
                if (name.equals("project_mining:basic_mining_rig") || name.equals("project_mining:server_mining_rig")
                        || name.equals("project_mining:asic_rock"))
                    state.putString(key, MiningIds.canonicalSavedItemId(name));
            }
        }
        return data;
    }
}

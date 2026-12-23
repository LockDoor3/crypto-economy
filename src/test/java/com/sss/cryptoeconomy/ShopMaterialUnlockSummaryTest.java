package com.sss.cryptoeconomy;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

public final class ShopMaterialUnlockSummaryTest {
    public static void main(String[] args) {
        var forge = new CompoundTag();
        ShopResearch.grantIds(forge, List.of("minecraft:stone", "project_mining:asic_rock"));
        var ids = new ArrayList<ResourceLocation>();
        ids.add(ResourceLocation.parse("minecraft:stone"));
        ids.add(ResourceLocation.parse("crypto_economy:asic_rock"));
        for (int i=9; i>=0; i--) ids.add(ResourceLocation.parse("test:material_" + i));
        ids.add(ResourceLocation.parse("test:material_0"));
        var untouched = forge.copy();
        var missing = ShopResearch.missingMaterialIds(forge, ids);
        if (missing.count()!=10 || missing.sample().size()!=8
                || !missing.sample().get(0).toString().equals("test:material_0")
                || !missing.sample().get(7).toString().equals("test:material_7")
                || !forge.equals(untouched))
            throw new AssertionError("bounded, deduplicated and read-only; old mining ID recognized");
        ShopResearch.grantIds(forge, ids.stream().map(ResourceLocation::toString).toList());
        if (ShopResearch.missingMaterialIds(forge, ids).count()!=0)
            throw new AssertionError("the admin grant is immediately visible to construction");
        System.out.println("Construction research sees shop unlocks and legacy aliases without mutating player data.");
    }
}

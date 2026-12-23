package com.sss.cryptoeconomy;

import com.sss.mining.MiningIds;
import java.math.BigInteger;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/** Payment-only research for ordinary GPUs and the 170HX server cassette. */
final class GpuShopPolicy {
    private GpuShopPolicy() {}

    static int researchUnits(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id == null || !CryptoEconomy.ID.equals(id.getNamespace()) ? 0 : researchUnits(id.getPath());
    }

    /** Null leaves non-hardware offers on their existing research rule. */
    static BigInteger researchFee(ItemStack stack, BigInteger bundlePrice, int bundle) {
        if (stack.isEmpty()) return null;
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id == null || !CryptoEconomy.ID.equals(id.getNamespace()) ? null
                : researchFee(id.getPath(),bundlePrice,bundle);
    }

    static BigInteger researchFee(String id, BigInteger bundlePrice, int bundle) {
        int units=researchUnits(id);
        if(units<=0)return null;
        if(bundlePrice.signum()<=0||bundle<1)return BigInteger.ZERO;
        if("rtx_2060_super".equals(id)||"rtx_2060_ti".equals(id))return BigInteger.valueOf(100_000);
        return ShopResearchCost.price(bundlePrice,bundle,units);
    }

    static int researchUnits(String id) {
        return "gpu_module_170hx".equals(id) ? 5 : MiningIds.gpuPath(id) ? 4 : 0;
    }
}
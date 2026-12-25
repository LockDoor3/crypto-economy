package com.sss.cryptoeconomy;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import java.math.BigInteger;
public final class AchievementShopPolicyTest {
    private static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();var registry=VanillaRegistries.createWorldLookup();
        com.sss.cryptoeconomy.realty.PortRealtyBootstrap.bindTestItems(registry,Items.STONE,Items.DIAMOND_BOOTS,Items.ENDER_PEARL);
        check(ShopResearchCost.required(new ItemStack(Items.STONE),false)==64);
        check(ShopResearchCost.required(new ItemStack(Items.STONE),true)==16);
        check(ShopResearchCost.required(new ItemStack(Items.ENDER_PEARL),true)==16);
        check(ShopResearchCost.surchargeUnits(1,1,false)==4&&ShopResearchCost.surchargeUnits(1,1,true)==1);
        check(ShopResearchCost.price(BigInteger.valueOf(10),1,16).equals(BigInteger.valueOf(160)));
        System.out.println("AchievementShopPolicyTest passed: ordinary stacks, singles, untouched 16-stack items and price");
    }
}

package com.sss.cryptoeconomy;

import net.minecraft.nbt.CompoundTag;

public final class ShopAutoDepositPreferenceTest {
    public static void main(String[] args){
        var settings=new CompoundTag();
        String key=CryptoEconomy.ID+"_shop_auto_deposit";
        check(LaptopMenu.autoDepositPreference(settings),"missing preference means On");
        if(settings.contains(key))throw new AssertionError("reading the default must not write player data");
        settings.putBoolean(key,false);
        check(!LaptopMenu.autoDepositPreference(settings),"saved Off is preserved");
        settings.putBoolean(key,true);
        check(LaptopMenu.autoDepositPreference(settings),"saved On is preserved");
        settings.putString(key,"unrecognized");
        check(LaptopMenu.autoDepositPreference(settings),"an invalid value falls back to default");
        System.out.println("Shop Auto defaults to On and preserves an explicitly stored preference.");
    }
    private static void check(boolean passed,String what){if(!passed)throw new AssertionError(what);}
}

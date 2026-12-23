package com.sss.cryptoeconomy;

import java.math.BigInteger;

public final class ShopResearchCostTest {
    private static void check(boolean yes){if(!yes)throw new AssertionError();}
    public static void main(String[] args){
        for(String tag:new String[]{"nugget","nuggets","nuggets/iron","nugget/gold"})check(ShopResearchCost.isNuggetTag(tag));
        for(String tag:new String[]{"iron_nugget","ingots","not_nuggets"})check(!ShopResearchCost.isNuggetTag(tag));
        check(ShopResearchCost.required(64,true)==576);
        check(ShopResearchCost.required(64,false)==64);
        check(ShopResearchCost.required(16,false)==16);
        check(ShopResearchCost.required(1,false)==1);
        check(ShopResearchCost.surchargeUnits(1,1)==4);
        check(ShopResearchCost.surchargeUnits(16,16)==16);
        check(ShopResearchCost.surchargeUnits(64,64)==64);
        check(ShopResearchCost.surchargeUnits(64,ShopResearchCost.NUGGET_REQUIRED)==576);
        check(ShopResearchCost.surchargeUnits(64,1)==1); // Config card/laptop: artificial one-item requirement.
        check(ShopResearchCost.price(BigInteger.valueOf(125),1,ShopResearchCost.surchargeUnits(1,1))
                .equals(BigInteger.valueOf(500)));
        check(ShopResearchCost.price(BigInteger.ZERO,1,ShopResearchCost.surchargeUnits(1,1)).signum()==0);
        check(ShopResearchCost.price(BigInteger.valueOf(9),9,576).equals(BigInteger.valueOf(576)));
        check(ShopResearchCost.price(BigInteger.valueOf(20),4,576).equals(BigInteger.valueOf(2880)));
        check(ShopResearchCost.price(BigInteger.ONE,5,576).signum()==0);
        System.out.println("Verified nugget tags, the 576-item threshold and matching exact study fees.");
    }
}

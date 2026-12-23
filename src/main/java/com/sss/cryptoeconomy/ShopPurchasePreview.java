package com.sss.cryptoeconomy;

import java.math.BigInteger;

/** Client affordance; the authoritative wallet and inventory still validate the transaction. */
final class ShopPurchasePreview {
    enum Tone { UNKNOWN, AFFORDABLE, UNAFFORDABLE }

    static Tone tone(boolean learned,BigInteger balance,BigInteger price){
        if(!learned||balance==null||price==null||price.signum()<=0)return Tone.UNKNOWN;
        return balance.compareTo(price)>=0?Tone.AFFORDABLE:Tone.UNAFFORDABLE;
    }

    /** Quantity for the existing purchase flow, which buys whole priced bundles. */
    static int maxBundles(BigInteger balance,BigInteger bundlePrice,int bundleSize,int maxStack,
                          int freeItems,int maxLots){
        if(tone(true,balance,bundlePrice)!=Tone.AFFORDABLE||bundleSize<=0||maxLots<=0)return 0;
        int cap=Math.min(maxLots,Math.min(maxStack,freeItems)/bundleSize);
        if(cap<=0)return 0;
        return balance.divide(bundlePrice).min(BigInteger.valueOf(cap)).intValueExact();
    }

    /** Quote an exact one-item lot if possible; otherwise retain the original bundle. */
    static BigInteger quickLotPrice(BigInteger bundlePrice,int bundleSize){
        if(bundlePrice==null||bundlePrice.signum()<=0||bundleSize<=0)return BigInteger.ZERO;
        var unit=bundlePrice.divideAndRemainder(BigInteger.valueOf(bundleSize));
        return unit[1].signum()==0?unit[0]:bundlePrice;
    }

    /** Physical items deliverable by Shift-click; never charge a fractional cent. */
    static int maxQuickItems(BigInteger balance,BigInteger bundlePrice,int bundleSize,int maxStack,int freeItems){
        BigInteger lotPrice=quickLotPrice(bundlePrice,bundleSize);
        if(lotPrice.signum()<=0)return 0;
        int lotSize=lotPrice.equals(bundlePrice)?bundleSize:1;
        return lotSize*maxBundles(balance,lotPrice,lotSize,Math.min(64,maxStack),freeItems,64);
    }

    private ShopPurchasePreview(){}
}

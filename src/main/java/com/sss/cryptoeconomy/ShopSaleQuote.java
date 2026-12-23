package com.sss.cryptoeconomy;

import java.math.BigInteger;

/** Laptop sales use an exact whole-cent unit quote, revalidated before reservation. */
final class ShopSaleQuote {
    private ShopSaleQuote() {}

    static BigInteger unit(BigInteger cents,int bundle){
        if(cents==null||cents.signum()<=0||bundle<=0)return BigInteger.ZERO;
        var split=cents.divideAndRemainder(BigInteger.valueOf(bundle));
        return split[1].signum()==0?split[0]:BigInteger.ZERO;
    }

    static boolean unchanged(BigInteger expected,BigInteger liveCents,int liveBundle){
        return expected!=null&&expected.signum()>0&&expected.equals(unit(liveCents,liveBundle));
    }
}

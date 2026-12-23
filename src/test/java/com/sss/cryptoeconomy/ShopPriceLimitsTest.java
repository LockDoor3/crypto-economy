package com.sss.cryptoeconomy;

import java.math.BigDecimal;
import java.math.BigInteger;

public final class ShopPriceLimitsTest {
    public static void main(String[] args) {
        BigInteger cap = ShopPriceLimits.MAX_CENTS;
        check(new BigDecimal(cap, 2).compareTo(new BigDecimal("10000000000000000000000000")) == 0,
                "10 septillion USDT cap");
        check(cap.equals(ShopPriceLimits.parseCanonical(cap.toString())), "max accepted");
        check(ShopPriceLimits.parseCanonical(cap.add(BigInteger.ONE).toString()) == null, "max plus cent rejected");
        BigInteger price = new BigInteger("412316860416").multiply(BigInteger.valueOf(4));
        check(price.equals(ShopPriceLimits.parseCanonical(price.toString())), "four expensive inputs accepted");
        BigInteger overLong = BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.ONE);
        check(overLong.equals(ShopPriceLimits.parseCanonical(overLong.toString())), "price above signed long accepted");
        check(ShopPriceLimits.parseCanonical("0") == null, "zero rejected");
        check(ShopPriceLimits.parseCanonical("01") == null, "wire requires canonical decimal");
        check(ShopPriceLimits.parseCanonical("1e27") == null, "wire rejects scientific notation");
        check(BigInteger.TEN.equals(ShopPriceLimits.parseConfigured("+00010")), "legacy manual offer accepted");
        BigInteger two = BigInteger.TWO;
        check(cap.equals(ShopPriceLimits.ceilCents(cap.multiply(two).subtract(BigInteger.ONE), two)),
                "round fraction up to cap");
        check(!ShopPriceLimits.valid(ShopPriceLimits.ceilCents(cap.multiply(two).add(BigInteger.ONE), two)),
                "round fraction above cap without clamping");
    }

    private static void check(boolean passed, String label) {
        if (!passed) throw new AssertionError(label);
    }
}

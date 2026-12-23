package com.sss.cryptoeconomy;

import java.math.BigInteger;

/** The catalogue cap applies to each offer, not the wallet or a multi-offer total. */
final class ShopPriceLimits {
    static final BigInteger MAX_CENTS = BigInteger.TEN.pow(27); // 10^25 USDT
    static final int CANONICAL_MAX_DIGITS = MAX_CENTS.toString().length();

    private ShopPriceLimits() {}

    static boolean valid(BigInteger cents) {
        return cents != null && cents.signum() > 0 && cents.compareTo(MAX_CENTS) <= 0;
    }

    /** Positive canonical decimal used on the wire, bounded before allocating a BigInteger. */
    static BigInteger parseCanonical(String value) {
        if (value == null || value.isEmpty() || value.length() > CANONICAL_MAX_DIGITS
                || value.charAt(0) < '1' || value.charAt(0) > '9') return null;
        for (int i = 1; i < value.length(); i++) {
            if (value.charAt(i) < '0' || value.charAt(i) > '9') return null;
        }
        BigInteger cents = new BigInteger(value);
        return valid(cents) ? cents : null;
    }

    /** Preserve manually entered positive prices with a plus sign or leading zeroes. */
    static BigInteger parseConfigured(String value) {
        int begin = value.startsWith("+") ? 1 : 0;
        while (begin < value.length() && value.charAt(begin) == '0') begin++;
        return value.length() - begin <= CANONICAL_MAX_DIGITS ? parseCanonical(value.substring(begin)) : null;
    }

    /** Player-facing price: plain USDT with at most two decimal places. */
    static BigInteger parseUsdtCents(String value){
        if(value==null||value.length()>CANONICAL_MAX_DIGITS+3||
                !value.matches("[0-9]+(?:[.][0-9]{1,2})?"))return null;
        BigInteger cents=new java.math.BigDecimal(value).movePointRight(2).toBigIntegerExact();
        return valid(cents)?cents:null;
    }

    static BigInteger ceilCents(BigInteger numerator, BigInteger denominator) {
        BigInteger[] result = numerator.divideAndRemainder(denominator);
        return result[1].signum() > 0 ? result[0].add(BigInteger.ONE) : result[0];
    }
}

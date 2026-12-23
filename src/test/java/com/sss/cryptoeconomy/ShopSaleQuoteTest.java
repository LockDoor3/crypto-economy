package com.sss.cryptoeconomy;

import java.math.BigInteger;

public final class ShopSaleQuoteTest {
    public static void main(String[] args) {
        BigInteger penny=BigInteger.ONE;
        BigInteger huge=BigInteger.TEN.pow(27);
        check(ShopSaleQuote.unchanged(penny,penny,1),"one cent remains valid");
        check(ShopSaleQuote.unchanged(penny,BigInteger.valueOf(64),64),"equivalent live bundle");
        check(ShopSaleQuote.unchanged(huge,huge,1),"exact large value");
        check(!ShopSaleQuote.unchanged(huge,huge.subtract(penny),1),"reject even one cent less at the cap");
        check(!ShopSaleQuote.unchanged(penny,BigInteger.TWO,1),"reject changed price in either direction");
        check(!ShopSaleQuote.unchanged(BigInteger.TWO,penny,1),"reject changed price in either direction");
        check(!ShopSaleQuote.unchanged(penny,BigInteger.valueOf(3),2),"fractional cent cannot fund unit sale");
        check(!ShopSaleQuote.unchanged(penny,null,0)&&!ShopSaleQuote.unchanged(BigInteger.ZERO,penny,1),
                "no missing or zero live quote");
        System.out.println("Sale quote: exact small/large unit comparison and stale-price rejection passed.");
    }
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
}

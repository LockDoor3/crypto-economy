package com.sss.cryptoeconomy;

import java.math.BigDecimal;

public final class ShopPriceDisplayTest {
    public static void main(String[] args) {
        var five = java.math.BigInteger.valueOf(5);
        if (!java.math.BigInteger.valueOf(2).equals(ShopMaterialPrice.prorateRealty(five,3,1))
                || !java.math.BigInteger.valueOf(4).equals(ShopMaterialPrice.prorateRealty(five,3,2))
                || !five.equals(ShopMaterialPrice.prorateRealty(five,3,3))
                || !java.math.BigInteger.valueOf(7).equals(ShopMaterialPrice.prorateRealty(five,3,4))
                || ShopMaterialPrice.prorateRealty(five,3,0)!=null
                || ShopResearchCost.price(five,3,1).signum()!=0)
            throw new AssertionError("Construction proration must round once and leave shop exact-price rules unchanged.");
        expectBalance("989557.08377079", "$989,557.08");
        expectBalance("1.99999999", "$1.99");
        expectBalance("1234", "$1,234.00");
        expect("0", "$0.00");
        expect("1234.5", "$1,234.50");
        expect("1234567.89", "$1,234,567.89");
        expect("0.00000001", "$0.00");
        expect("0.005", "$0.01");
        expect("1234.56789", "$1,234.57");
        expectCompact("1030000", "$1.03 M");
        expectCompact("4123168604.16", "$4.12 B");
        expectCompact("16492674416.64", "$16.49 B");
        expectCompact("10000000000000000000000000", "$10 Sp");
        // Formatter behavior above the current catalogue cap, near the wallet ceiling.
        expectCompact("99999999999999999999999999.99", "$100 Sp");
        expect("99999999999999999999999999.99", "$99,999,999,999,999,999,999,999,999.99");
        expect("10000000000000000000000000", "$10,000,000,000,000,000,000,000,000.00");
        expectCompact("128", "$128.00");
        expect("1000000000000000000000000", "$1,000,000,000,000,000,000,000,000.00");
    }
    private static void expectBalance(String value,String expected){
        String actual=ShopPriceDisplay.balanceDollars(new BigDecimal(value));
        if(!expected.equals(actual))throw new AssertionError(expected+" != "+actual);
    }
    private static void expectCompact(String value,String expected){
        String actual=ShopPriceDisplay.compactDollars(new BigDecimal(value));
        if(!expected.equals(actual))throw new AssertionError(expected+" != "+actual);
    }
    private static void expect(String value, String expected) {
        String actual = ShopPriceDisplay.dollars(new BigDecimal(value));
        if (!expected.equals(actual)) throw new AssertionError(expected + " != " + actual);
    }
}

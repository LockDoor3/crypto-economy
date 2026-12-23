package com.sss.cryptoeconomy;

import java.math.BigDecimal;

public final class NumericInputTest {
    public static void main(String[] args) {
        check("1K", false, "1000");
        check("1,5m", false, "1500000");
        check("2B", false, "2000000000");
        check("2t", false, "2000000000000");
        check("1kk", false, "1000000");
        check("3\u041a\u041c", false, "3000000000");
        check("1\u0431", false, "1000000000");
        check("1\u0432", false, "1000000000");
        check("0,5\u0442", false, "500000000000");
        check(" -.5K ", true, "-500");
        check(".5", false, "0.5");
        check("1.", false, "1");
        check("0.00001K", false, "0.01");
        check("3" + "T".repeat(12), false, "3E+144");
        for (String invalid : new String[]{"", "-", ".", "K", "K1", "1.2.3", "2e9", "2.K", "2,3.4", "1\u0020K", "-2K"}) {
            if (NumericInput.parse(invalid, false) != null) throw new AssertionError(invalid);
        }
        if (!NumericInput.accepts("-", true) || NumericInput.accepts("-", false) || !NumericInput.accepts("2,", false)
                || NumericInput.accepts("2K3", false) || NumericInput.accepts("2Q", false)
                || !NumericInput.hasSuffix("9\u043a") || NumericInput.hasSuffix("9.0"))
            throw new AssertionError("Partial editor grammar/aliases");
        if (NumericInput.parse("9".repeat(257), false) != null)
            throw new AssertionError("Bounded input");
        System.out.println("Numeric suffix expansion and editor grammar passed");
    }

    private static void check(String input, boolean signed, String expected) {
        var actual = NumericInput.parse(input, signed);
        if (actual == null || actual.compareTo(new BigDecimal(expected)) != 0)
            throw new AssertionError(input + " -> " + actual + "; expected " + expected);
    }
}
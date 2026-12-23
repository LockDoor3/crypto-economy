package com.sss.gambling;

import com.sss.cryptoeconomy.NumericInput;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.text.NumberFormat;
import java.util.Locale;

/** UI conversion for the virtual USDT ledger. Wires and game calculations use whole cents. */
final class UsdtAmounts {
    private static final int MAX_INPUT_LENGTH = 64;

    private UsdtAmounts() {}

    static boolean accepts(String text) {
        return text != null && text.length() <= MAX_INPUT_LENGTH && NumericInput.accepts(text, false);
    }

    /** Returns -1 for invalid, over-precision, or overflowing input. */
    static long parse(String text) {
        if (text == null) return -1;
        text = text.strip();
        if (text.length() > MAX_INPUT_LENGTH) return -1;
        BigDecimal value = NumericInput.parse(text, false);
        if (value == null) return -1;
        if (value.signum() == 0 && NumericInput.hasSuffix(text)) return 0;
        if (value.scale() > 2) return -1;
        try {
            return value.movePointRight(2).longValueExact();
        } catch (ArithmeticException ignored) {
            return -1;
        }
    }

    static String input(long cents){return input(BigInteger.valueOf(cents));}
    static String input(BigInteger cents){return new BigDecimal(cents,2).stripTrailingZeros().toPlainString();}

    static String exact(Number cents){
        BigInteger amount=asInteger(cents);
        var format=NumberFormat.getNumberInstance(Locale.US);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return format.format(new BigDecimal(amount,2));
    }

    static String compact(BigInteger cents) {
        BigInteger whole=cents.divide(BigInteger.valueOf(100));
        if(whole.abs().toString().length()<10)return exact(cents);
        String compact=EmcFormatter.format(whole,EmcFormatter.Mode.STATISTICS);
        return compact.equals(EmcFormatter.exact(whole))?exact(cents):compact;
    }

    private static BigInteger asInteger(Number number){
        return number instanceof BigInteger big?big:BigInteger.valueOf(number.longValue());
    }
}

package com.sss.gambling;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

final class EmcFormatter {
    enum Mode { STATISTICS, BALANCE, EXACT }

    private static final String[] SCALE = {"Billion", "Trillion", "Quadrillion", "Quintillion", "Sextillion",
            "Septillion", "Octillion", "Nonillion", "Decillion", "Undecillion", "Duodecillion", "Tredecillion",
            "Quattuordecillion", "Quindecillion", "Sexdecillion", "Septendecillion", "Octodecillion",
            "Novemdecillion", "Vigintillion"};

    static String exact(Object amount) { return NumberFormat.getIntegerInstance(Locale.US).format(amount); }

    static String format(BigInteger value, Mode mode) {
        BigInteger magnitude = value.abs();
        int group = (magnitude.toString().length() - 1) / 3;
        int min = mode == Mode.STATISTICS ? 3 : 5;
        if (mode == Mode.EXACT || group < min || group - 3 >= SCALE.length) return exact(value);
        BigDecimal shown = new BigDecimal(magnitude, 3 * group).setScale(2, RoundingMode.HALF_UP);
        if (shown.compareTo(BigDecimal.valueOf(1000)) >= 0) {
            group++;
            if (group - 3 >= SCALE.length) return exact(value);
            shown = BigDecimal.ONE;
        }
        String units = shown.stripTrailingZeros().toPlainString();
        return (value.signum() < 0 ? "−" : "") + units + " " + SCALE[group - 3];
    }

    private EmcFormatter() {}
}


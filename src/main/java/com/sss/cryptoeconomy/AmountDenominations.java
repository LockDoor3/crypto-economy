package com.sss.cryptoeconomy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/** Display-only full denomination names. Never changes the amount used for trading. */
public final class AmountDenominations {
    private static final String[] ENGLISH = {"thousand", "million", "billion", "trillion",
            "quadrillion", "quintillion", "sextillion", "septillion"};
    // one, few, many, fractional (genitive singular).
    private static final String[][] RUSSIAN = {
            {"тысяча", "тысячи", "тысяч", "тысячи"},
            {"миллион", "миллиона", "миллионов", "миллиона"},
            {"миллиард", "миллиарда", "миллиардов", "миллиарда"},
            {"триллион", "триллиона", "триллионов", "триллиона"},
            {"квадриллион", "квадриллиона", "квадриллионов", "квадриллиона"},
            {"квинтиллион", "квинтиллиона", "квинтиллионов", "квинтиллиона"},
            {"секстиллион", "секстиллиона", "секстиллионов", "секстиллиона"},
            {"септиллион", "септиллиона", "септиллионов", "септиллиона"}
    };

    private AmountDenominations() {}

    public static String format(BigDecimal amount, String languageTag, int fractionDigits) {
        if (amount == null) return "-";
        int digits = Math.max(0, Math.min(8, fractionDigits));
        int exponent = amount.signum() == 0 ? 0 : amount.precision() - amount.scale() - 1;
        int group = exponent / 3;
        if (group < 1 || group > ENGLISH.length) return grouped(amount, digits);

        // Choose the denomination from the original amount, then truncate toward zero.
        BigDecimal coefficient = amount.movePointLeft(group * 3)
                .setScale(digits, RoundingMode.DOWN).stripTrailingZeros();
        boolean russian = languageTag != null
                && Locale.forLanguageTag(languageTag.replace('_', '-')).getLanguage().equals("ru");
        String unit = russian ? RUSSIAN[group - 1][russianForm(coefficient)] : ENGLISH[group - 1];
        return coefficient.toPlainString() + " " + unit;
    }

    private static int russianForm(BigDecimal coefficient) {
        if (coefficient.scale() > 0) return 3;
        int n = coefficient.abs().intValueExact(); // Named coefficients are always below 1000.
        int lastTwo = n % 100;
        if (lastTwo >= 11 && lastTwo <= 14) return 2;
        return switch (n % 10) {
            case 1 -> 0;
            case 2, 3, 4 -> 1;
            default -> 2;
        };
    }

    private static String grouped(BigDecimal amount, int digits) {
        String value = amount.setScale(digits, RoundingMode.DOWN).stripTrailingZeros().toPlainString();
        int start = value.charAt(0) == '-' ? 1 : 0;
        int dot = value.indexOf('.');
        int end = dot < 0 ? value.length() : dot;
        var result = new StringBuilder(value.length() + end / 3);
        if (start == 1) result.append('-');
        for (int i = start; i < end; i++) {
            if (i > start && (end - i) % 3 == 0) result.append(',');
            result.append(value.charAt(i));
        }
        if (dot >= 0) result.append('.').append(value.substring(dot + 1));
        return result.toString();
    }
}

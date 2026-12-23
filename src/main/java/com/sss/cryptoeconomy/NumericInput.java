package com.sss.cryptoeconomy;

import java.math.BigDecimal;
import java.util.regex.Pattern;

/** Development-independent decimal entry grammar. Scaling/rounding/bounds belong to each field. */
public final class NumericInput {
    private static final int MAX_LENGTH = 256;
    private static final String SUFFIXES = "KkMmBbTt\u041a\u043a\u041c\u043c\u0411\u0431\u0412\u0432\u0422\u0442";
    private static final Pattern EDITING = Pattern.compile("-?[0-9]*(?:[.,][0-9]*)?[" + SUFFIXES + "]*");
    private static final Pattern COMPLETE =
            Pattern.compile("(-?(?:[0-9]+(?:[.,][0-9]*)?|[.,][0-9]+))([" + SUFFIXES + "]*)");

    private NumericInput() {}

    public static boolean accepts(String text, boolean allowNegative) {
        return text != null && text.length() <= MAX_LENGTH
                && (allowNegative || !text.startsWith("-")) && EDITING.matcher(text).matches();
    }

    /** Returns the exact number after expansion, or null for malformed and incomplete inputs. */
    public static BigDecimal parse(String text, boolean allowNegative) {
        if (text == null) return null;
        text = text.strip();
        if (text.length() > MAX_LENGTH || (!allowNegative && text.startsWith("-"))) return null;
        var match = COMPLETE.matcher(text);
        if (!match.matches()) return null;

        String mantissa = match.group(1).replace(',', '.');
        String suffixes = match.group(2);
        if (!suffixes.isEmpty() && mantissa.endsWith(".")) return null;
        int exponent = 0;
        for (int i = 0; i < suffixes.length(); i++) {
            exponent += switch (Character.toUpperCase(suffixes.charAt(i))) {
                case 'K', '\u041a' -> 3;
                case 'M', '\u041c' -> 6;
                case 'B', '\u0411', '\u0412' -> 9;
                default -> 12;
            };
        }
        try {
            return new BigDecimal(mantissa).scaleByPowerOfTen(exponent);
        } catch (NumberFormatException | ArithmeticException invalid) {
            return null;
        }
    }

    public static boolean hasSuffix(String text) {
        return text != null && !text.isEmpty() && SUFFIXES.indexOf(text.charAt(text.length() - 1)) >= 0;
    }
}
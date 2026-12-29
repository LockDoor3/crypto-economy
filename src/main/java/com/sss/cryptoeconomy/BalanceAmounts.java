package com.sss.cryptoeconomy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.function.BiFunction;

/** Display-only USDT formatting. Ledger values and transaction limits are unchanged. */
public final class BalanceAmounts {
    public static final BigDecimal COMPACT_AT = new BigDecimal("10000000000000000000000000"); // 10 septillion USDT
    private static final BigDecimal SHOP_GAMBLING_COMPACT_AFTER = new BigDecimal("1000000000000");
    private BalanceAmounts() {}

    public static String exact(BigDecimal amount) {
        if (amount == null) return "-";
        String plain = amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
        int dot = plain.indexOf('.'), start = plain.charAt(0) == '-' ? 1 : 0;
        var result = new StringBuilder(plain.length() + dot / 3);
        if (start != 0) result.append('-');
        for (int i = start; i < dot; i++) {
            if (i > start && (dot - i) % 3 == 0) result.append(',');
            result.append(plain.charAt(i));
        }
        return result.append(plain, dot, plain.length()).toString();
    }

    public static String exact(BigInteger cents) {
        return cents == null ? "-" : exact(new BigDecimal(cents, 2));
    }

    /** Test original magnitude before any rounding; narrow widgets scale the string instead of changing it. */
    public static String badge(BigDecimal amount, String languageTag) {
        return badge(amount, languageTag, null);
    }

    public static String badge(BigDecimal amount, String languageTag, BiFunction<String, String, String> translate) {
        if (amount == null) return ":";
        if (amount.abs().compareTo(COMPACT_AT) < 0) return exact(amount);
        return compact(amount, languageTag, translate);
    }

    /** Shop and Gambling alone use the earlier, strictly greater-than-one-trillion boundary. */
    public static String shopGamblingBadge(BigDecimal amount, String languageTag) {
        return shopGamblingBadge(amount, languageTag, null);
    }

    public static String shopGamblingBadge(BigDecimal amount, String languageTag,
                                           BiFunction<String, String, String> translate) {
        if (amount == null) return ":";
        if (amount.abs().compareTo(SHOP_GAMBLING_COMPACT_AFTER) <= 0) return exact(amount);
        return compact(amount, languageTag, translate);
    }

    private static String compact(BigDecimal amount, String languageTag, BiFunction<String, String, String> translate) {
        int digits = amount.precision() - amount.scale();
        if (digits <= 66) return AmountDenominations.format(amount, languageTag, 2, translate);
        // Beyond the named-number range, keep an explicitly abbreviated bounded label,
        // never scientific notation or a misleading saturated numerical value. Hover still gives every cent.
        boolean russian = languageTag != null && Locale.forLanguageTag(languageTag.replace('_','-')).getLanguage().equals("ru");
        String prefix = amount.abs().unscaledValue().toString();
        String digitCount = String.format(Locale.US, "%,d", digits);
        String count = translate != null && AmountDenominations.hasAdditionalLocale(languageTag)
                ? translate.apply("gui.crypto_exchange.balance.digit_count", digitCount)
                : digitCount + (russian ? " цифр" : " digits");
        return (amount.signum() < 0 ? "-" : "") + prefix.substring(0, Math.min(3, prefix.length()))
                + "… (" + count + ")";
    }
}

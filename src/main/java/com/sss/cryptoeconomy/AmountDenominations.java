package com.sss.cryptoeconomy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.Set;
import java.util.function.BiFunction;

/** Display-only full denomination names. Never changes the amount used for trading. */
public final class AmountDenominations {
    private static final String[] ENGLISH = {"thousand", "million", "billion", "trillion",
            "quadrillion", "quintillion", "sextillion", "septillion",
            "octillion", "nonillion", "decillion", "undecillion", "duodecillion", "tredecillion", "quattuordecillion", "quindecillion", "sexdecillion", "septendecillion", "octodecillion", "novemdecillion", "vigintillion"};
    // one, few, many, fractional (genitive singular).
    private static final String[][] RUSSIAN = {
            {"тысяча", "тысячи", "тысяч", "тысячи"},
            {"миллион", "миллиона", "миллионов", "миллиона"},
            {"миллиард", "миллиарда", "миллиардов", "миллиарда"},
            {"триллион", "триллиона", "триллионов", "триллиона"},
            {"квадриллион", "квадриллиона", "квадриллионов", "квадриллиона"},
            {"квинтиллион", "квинтиллиона", "квинтиллионов", "квинтиллиона"},
            {"секстиллион", "секстиллиона", "секстиллионов", "секстиллиона"},
            {"септиллион", "септиллиона", "септиллионов", "септиллиона"},
            {"октиллион", "октиллиона", "октиллионов", "октиллиона"},
            {"нониллион", "нониллиона", "нониллионов", "нониллиона"},
            {"дециллион", "дециллиона", "дециллионов", "дециллиона"},
            {"ундециллион", "ундециллиона", "ундециллионов", "ундециллиона"},
            {"дуодециллион", "дуодециллиона", "дуодециллионов", "дуодециллиона"},
            {"тредециллион", "тредециллиона", "тредециллионов", "тредециллиона"},
            {"кваттуордециллион", "кваттуордециллиона", "кваттуордециллионов", "кваттуордециллиона"},
            {"квиндециллион", "квиндециллиона", "квиндециллионов", "квиндециллиона"},
            {"сексдециллион", "сексдециллиона", "сексдециллионов", "сексдециллиона"},
            {"септендециллион", "септендециллиона", "септендециллионов", "септендециллиона"},
            {"октодециллион", "октодециллиона", "октодециллионов", "октодециллиона"},
            {"новемдециллион", "новемдециллиона", "новемдециллионов", "новемдециллиона"},
            {"вигинтиллион", "вигинтиллиона", "вигинтиллионов", "вигинтиллиона"}
    };

    private static final Set<String> ADDITIONAL_LOCALES = Set.of("de_de", "es_es", "fr_fr", "it_it",
            "ja_jp", "ko_kr", "nl_nl", "pl_pl", "pt_br", "tr_tr", "uk_ua", "zh_cn", "zh_tw", "cs_cz", "id_id");

    private AmountDenominations() {}

    static boolean hasAdditionalLocale(String languageTag) {
        return languageTag != null && ADDITIONAL_LOCALES.contains(languageTag.toLowerCase(Locale.ROOT).replace('-', '_'));
    }

    public static String format(BigDecimal amount, String languageTag, int fractionDigits) {
        return format(amount, languageTag, fractionDigits, null);
    }

    public static String format(BigDecimal amount, String languageTag, int fractionDigits,
                                BiFunction<String, String, String> translate) {
        if (amount == null) return "-";
        int digits = Math.max(0, Math.min(8, fractionDigits));
        int exponent = amount.signum() == 0 ? 0 : amount.precision() - amount.scale() - 1;
        int group = exponent / 3;
        if (group < 1 || group > ENGLISH.length) return grouped(amount, digits);

        // Choose the denomination from the original amount, then truncate toward zero.
        BigDecimal coefficient = amount.movePointLeft(group * 3)
                .setScale(digits, RoundingMode.DOWN).stripTrailingZeros();
        // The Exchange already defines each exponent explicitly for both short and long scales.
        // Reuse its active-language translations rather than mapping English -illion words.
        if (translate != null && hasAdditionalLocale(languageTag))
            return translate.apply("gui.crypto_exchange.scale." + group * 3, coefficient.toPlainString());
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

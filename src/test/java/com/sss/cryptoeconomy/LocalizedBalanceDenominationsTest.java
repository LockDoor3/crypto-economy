package com.sss.cryptoeconomy;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.BiFunction;

/** Test exponent selection separately from translated prose; no Minecraft boot required. */
public final class LocalizedBalanceDenominationsTest {
    private static final BiFunction<String, String, String> TRANSLATE = (key, value) -> key + "=" + value;
    private static final List<String> LANGS = List.of("de_de", "es_es", "fr_fr", "it_it", "ja_jp", "ko_kr",
            "nl_nl", "pl_pl", "pt_br", "tr_tr", "uk_ua", "zh_cn", "zh_tw", "cs_cz", "id_id");
    private static final BigDecimal CENT = new BigDecimal("0.01");
    private static String label(int exp, String coefficient) { return "gui.crypto_exchange.scale." + exp + "=" + coefficient; }
    public static void main(String[] args) {
        int checks = 0;
        for (String lang : LANGS) {
            for (int exp = 3; exp <= 63; exp += 3) {
                BigDecimal value = new BigDecimal("1.239").scaleByPowerOfTen(exp);
                expect(AmountDenominations.format(value, lang, 2, TRANSLATE), label(exp, "1.23")); checks++;
                expect(AmountDenominations.format(value.negate(), lang, 2, TRANSLATE), label(exp, "-1.23")); checks++;
            }
            BigDecimal trillion = new BigDecimal("1000000000000.00");
            expect(BalanceAmounts.shopGamblingBadge(trillion.subtract(CENT), lang, TRANSLATE), "999,999,999,999.99"); checks++;
            expect(BalanceAmounts.shopGamblingBadge(trillion, lang, TRANSLATE), "1,000,000,000,000.00"); checks++;
            expect(BalanceAmounts.shopGamblingBadge(trillion.add(CENT), lang, TRANSLATE), label(12, "1")); checks++;
            expect(BalanceAmounts.badge(trillion.add(CENT), lang, TRANSLATE), "1,000,000,000,000.01"); checks++;
            expect(BalanceAmounts.exact(trillion.add(CENT)), "1,000,000,000,000.01"); checks++;
            BigDecimal wallet = BalanceAmounts.COMPACT_AT;
            expect(BalanceAmounts.badge(wallet.subtract(CENT), lang, TRANSLATE), "9,999,999,999,999,999,999,999,999.99"); checks++;
            expect(BalanceAmounts.badge(wallet, lang, TRANSLATE), label(24, "10")); checks++;
            expect(BalanceAmounts.exact(wallet.add(CENT)), "10,000,000,000,000,000,000,000,000.01"); checks++;
            expect(BalanceAmounts.badge(new BigDecimal("999").scaleByPowerOfTen(64), lang, TRANSLATE),
                    "999… (gui.crypto_exchange.balance.digit_count=67)"); checks++;
        }
        expect(BalanceAmounts.badge(BalanceAmounts.COMPACT_AT, "en_us", TRANSLATE), "10 septillion"); checks++;
        expect(BalanceAmounts.badge(BalanceAmounts.COMPACT_AT, "ru_ru", TRANSLATE), "10 септиллионов"); checks++;
        System.out.println("Verified " + checks + " localized display checks across 15 locales.");
    }
    private static void expect(String actual, String expected) {
        if (!actual.equals(expected)) throw new AssertionError("Expected " + expected + ", got " + actual);
    }
}

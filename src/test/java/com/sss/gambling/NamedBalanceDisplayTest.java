package com.sss.gambling;

import com.sss.cryptoeconomy.AmountDenominations;
import com.sss.cryptoeconomy.client.BalanceMotion;
import java.math.BigDecimal;
import java.util.function.ToIntFunction;

public final class NamedBalanceDisplayTest {
    public static void main(String[] args) {
        expect("499000000000000", "499 триллионов");
        expect("1000", "1 тысяча");
        expect("21000000", "21 миллион");
        expect("22000000", "22 миллиона");
        expect("11000000", "11 миллионов");
        expect("1149000000", "1.14 миллиарда");
        expect("-499999999999999.99", "-499.99 триллиона");
        expect("999999.99", "999.99 тысячи");
        expect("999999999999999.99", "999.99 триллиона");
        expect("1000000000000000", "1 квадриллион");
        expect("100000000000000000000000000", "100 септиллионов");
        check(AmountDenominations.format(new BigDecimal("499000000000000"), "en_us", 2)
                .equals("499 trillion"), "English full denomination");

        ToIntFunction<String> measure = value -> value.length() * 6;
        var badge = new BalanceDisplay();
        var small = badge.namedFrame(cents("1500"), "ru_ru", measure, 250, 130, 0);
        check(small.number().equals("1,500.00"), "Small balances stay exact if they fit");
        check(badge.namedFrame(cents("999999999999.99"), "ru_ru", measure, 250, 48, 0)
                .number().equals("999,999,999,999.99"), "Values below one trillion stay numeric even in a tiny badge");
        check(badge.namedFrame(cents("999999999999.999"), "en_us", measure, 250, 48, 0)
                .number().equals("1,000,000,000,000.00"), "Rounding to cents cannot trigger a named denomination early");
        check(badge.namedFrame(cents("1000000000000"), "ru_ru", measure, 250, 70, 0)
                .number().equals("1 триллион"), "One trillion uses the full Russian name");
        check(badge.namedFrame(cents("-1150000000000"), "en_us", measure, 250, 70, 0)
                .number().equals("-1.15 trillion"), "Negative and fractional trillion balances are formatted consistently");
        var large = badge.namedFrame(cents("499000000000000"), "ru_ru", measure, 250, 82, 0);
        check(large.number().equals("499 триллионов"), "Named forms survive tiny width");
        check(small.left() == large.left(), "Width changes still animate");
        var roomy = badge.namedFrame(cents("499000000000000"), "ru_ru", measure, 250, 82, 200);
        float width = roomy.right() - roomy.left();
        int textWidth = measure.applyAsInt(roomy.number());
        float scale = roomy.scaleToFit(textWidth);
        check(width <= 82 && scale > 0 && scale < 1 && textWidth * scale <= width - BalanceDisplay.PAD * 2 + .001f,
                "Scale uses only the panel interior");
        check(badge.exact().equals("499,000,000,000,000.00"), "Exact value remains available");
        check(badge.namedFrame(cents("499000000000000"), "en_us", measure, 250, 130, 200)
                .number().equals("499 trillion"), "Language change invalidates named cache");
        var narrow = badge.namedFrame(cents("999999999999.99"), "en_us", measure, 250, 48, 200, "999 B");
        check(narrow.number().equals("999 B") && badge.exact().equals("999,999,999,999.99"),
                "Opt-in badge abbreviation keeps full hover amount");
        var wide = badge.namedFrame(cents("999999999999.99"), "en_us", measure, 250, 140, 200, "999 B");
        check(wide.number().equals("999,999,999,999.99"), "Full value still preferred when it fits");
        BalanceMotion motion = new BalanceMotion();
        motion.accept(cents("100"), 0);
        check(motion.amountAt(0).equals(cents("100.00")), "First snapshot is immediate");
        motion.accept(cents("200"), 10);
        var midCredit = motion.amountAt(110);
        check(midCredit.compareTo(cents("100")) > 0 && midCredit.compareTo(cents("200")) < 0,
                "Credit interpolates upward");
        var counting = badge.namedFrame(cents("200"), midCredit, "en_us", measure, 250, 140, 110, null);
        check(counting.number().equals(midCredit.toPlainString()) && badge.exact().equals("200.00"),
                "Animation paints the sample but leaves the exact amount intact");
        motion.accept(cents("200.00"), 110);
        check(motion.amountAt(110).equals(midCredit), "Repeated confirmed amount does not restart motion");
        motion.accept(cents("30"), 110);
        check(motion.amountAt(110).equals(midCredit), "A new debit starts at the displayed value");
        check(motion.amountAt(240).compareTo(midCredit) < 0 && motion.amountAt(370).equals(cents("30.00")),
                "Debit interpolates downward and settles exactly");
        motion.accept(null, 380);
        check(motion.amountAt(390) == null, "Unknown balance clears the animation");
        motion.accept(cents("40"), 400);
        check(motion.amountAt(400).equals(cents("40.00")), "Reconnect does not animate from the prior value");
        System.out.println("Verified full balance denominations, no threshold promotion and narrow badge fitting.");
    }

    private static BigDecimal cents(String amount) {
        return new BigDecimal(amount);
    }

    private static void expect(String amount, String shown) {
        String actual = AmountDenominations.format(new BigDecimal(amount), "ru_ru", 2);
        check(actual.equals(shown), amount + " expected [" + shown + "] but got [" + actual + "]");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}

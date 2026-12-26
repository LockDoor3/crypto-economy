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
        var precise=badge.namedFrame(cents("49999999872269949.66"), "ru_ru", measure, 250, 82, 200);
        check(precise.number().equals("49,999,999,872,269,949.66"), "Large screenshot balance is exact in tiny badge");
        check(precise.scaleToFit(measure.applyAsInt(precise.number())) > 0 &&
                precise.scaleToFit(measure.applyAsInt(precise.number())) * measure.applyAsInt(precise.number())
                        <= precise.right()-precise.left()-BalanceDisplay.PAD*2+.001f, "Exact digits scale inside badge");
        check(badge.exact().equals(precise.number()),"Exact copy and tooltip preserve every cent");
        check(badge.namedFrame(cents("1000000000000"), "ru_ru", measure, 250, 70, 0).number().equals("1,000,000,000,000.00"),"Trillion stays numeric");
        check(badge.namedFrame(cents("9999999999999999999999999.99"), "en_us", measure, 250, 48, 0)
                .number().equals("9,999,999,999,999,999,999,999,999.99"),"Last cent before 10 septillion stays exact");
        check(badge.namedFrame(cents("9999999999999999999999999.999"), "en_us", measure, 250, 48, 0)
                .number().equals("10,000,000,000,000,000,000,000,000.00"),"Cent rounding cannot promote to names early");
        check(badge.namedFrame(cents("10000000000000000000000000"), "en_us", measure, 250, 48, 0)
                .number().equals("10 septillion"),"Exact inclusive compact threshold in USDT, not cents");
        check(badge.namedFrame(cents("10000000000000000000000000"), "ru_ru", measure, 250, 48, 0)
                .number().equals("10 септиллионов"),"Language cache changes denomination");
        check(badge.namedFrame(cents("-11500000000000000000000000"), "en_us", measure, 250, 48, 0)
                .number().equals("-11.5 septillion"),"Signed fractional denomination beyond threshold");
        check(badge.namedFrame(cents("1000000000000000000000000000"), "en_us", measure, 250, 48, 0)
                .number().equals("1 octillion"),"Higher named denominations remain readable");
        check(badge.namedFrame(cents("49999999872269949.66"), "en_us", measure, 250, 48, 200, "49 Q")
                .number().equals(precise.number()),"Caller cannot force premature compaction");
        var huge = java.math.BigInteger.TEN.pow(32767).subtract(java.math.BigInteger.ONE);
        var cap = new BalanceDisplay();
        var capFrame = cap.frame(huge,huge,measure,190,90,0);
        check(capFrame.number().equals("999… (32,765 digits)"), "Wire cap has bounded and clearly approximate label, not scientific");
        check(cap.exact().replace(",","").replace(".","").equals(huge.toString()), "No truncation in actual amount at wire cap");
        for (int w=15;w<=360;w++) {
            var frame = new BalanceDisplay().frame(new java.math.BigInteger("4999999987226994966"),
                    new java.math.BigInteger("4999999987226994966"),measure,500,w,0);
            float scale=frame.scaleToFit(measure.applyAsInt(frame.number()));
            check(frame.number().equals("49,999,999,872,269,949.66") && frame.left()>=500-w
                    && scale>0 && scale*measure.applyAsInt(frame.number())<=w-BalanceDisplay.PAD*2+.001f, "Exact amount and bounded fit for width "+w);
        }

        var boundary = new BigDecimal("1000000000000.00");
        var cent = new BigDecimal("0.01");
        var below = boundary.subtract(cent).movePointRight(2).toBigIntegerExact();
        var at = boundary.movePointRight(2).toBigIntegerExact();
        var above = boundary.add(cent).movePointRight(2).toBigIntegerExact();
        for (String lang:java.util.List.of("en_us","ru_ru")) {
            var compact = new BalanceDisplay();
            check(compact.shopGamblingFrame(below,below,lang,measure,320,220,0).number().equals("999,999,999,999.99"),
                    "Shop/Gambling one cent below trillion remains full "+lang);
            check(compact.shopGamblingFrame(at,at,lang,measure,320,220,200).number().equals("1,000,000,000,000.00"),
                    "Exactly one trillion remains full "+lang);
            check(compact.shopGamblingFrame(above,above,lang,measure,320,220,400).number().equals(lang.equals("ru_ru")?"1 триллион":"1 trillion"),
                    "Only strictly above one trillion is compact in Shop/Gambling "+lang);
            check(compact.exact().equals("1,000,000,000,000.01"),"Hover remains exact");
            check(compact.frame(above,above,lang,measure,320,220,400).number().equals("1,000,000,000,000.01"),
                    "Shared Realty/default badge must not inherit the Shop/Gambling threshold");
            check(compact.namedFrame(new BigDecimal(above,2),lang,measure,320,220,400).number().equals("1,000,000,000,000.01"),
                    "Named Wallet badge keeps its independent threshold");
            check(compact.shopGamblingFrame(above,above,lang,measure,320,220,400).number().equals(lang.equals("ru_ru")?"1 триллион":"1 trillion"),
                    "Cache honors each caller's distinct balance policy");
            var before25 = new BigDecimal("9999999999999999999999999.99");
            var exact25 = new BigDecimal("10000000000000000000000000.00");
            check(compact.namedFrame(before25,lang,measure,320,220,500).number().equals("9,999,999,999,999,999,999,999,999.99"),"Wallet last cent below 1e25 remains exact");
            check(compact.namedFrame(exact25,lang,measure,320,220,600).number().equals(lang.equals("ru_ru")?"10 септиллионов":"10 septillion"),"Wallet only compacts at 1e25");
            check(compact.shopGamblingFrame(above,at,lang,measure,320,220,700).number().equals("1,000,000,000,000.00"),
                    "Animated sample below or at threshold keeps full value");
            check(compact.exact().equals("1,000,000,000,000.01"),"Target precision independent of animated sample");
        }
        try {
            var src = java.nio.file.Path.of("src/main/java/com/sss");
            String shop = java.nio.file.Files.readString(src.resolve("cryptoeconomy/LaptopShopScreen.java"));
            String gambling = java.nio.file.Files.readString(src.resolve("gambling/GamblingScreen.java"));
            String realty = java.nio.file.Files.readString(src.resolve("cryptoeconomy/realty/RealtyHeader.java"));
            String wallet = java.nio.file.Files.readString(src.resolve("cryptoexchange/client/ExchangeScreen.java"));
            String hud = java.nio.file.Files.readString(src.resolve("cryptoeconomy/HudBalanceOverlay.java"));
            check(shop.contains("GamblingTheme.UsdtBadge.shopGambling()") && gambling.contains("balanceDisplay.shopGamblingFrame("),
                    "The two requested app entrypoints explicitly select early compaction");
            check(!realty.contains("shopGambling") && !wallet.contains("shopGambling") && !hud.contains("shopGambling")
                    && wallet.contains("balanceDisplay.renderNamed("), "Realty/HUD/Wallet keep the existing policy");
        } catch (java.io.IOException unavailable) { throw new AssertionError(unavailable); }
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

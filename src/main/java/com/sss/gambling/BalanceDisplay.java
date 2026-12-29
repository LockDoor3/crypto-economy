package com.sss.gambling;

import com.sss.cryptoeconomy.BalanceAmounts;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.function.ToIntFunction;

final class BalanceDisplay {
    static final int PAD = 7;
    static final int HEIGHT = 18;
    static final int LABEL_GAP = 8;
    private static final long DURATION = 200;

    record Frame(String number, float left, int right) {
        boolean contains(int mx, int my, int top) {
            return mx >= left && mx < right && my >= top && my < top + HEIGHT;
        }

        float scaleToFit(int textWidth) {
            return Math.max(0, Math.min(1, (right - left - PAD * 2) / Math.max(1, textWidth)));
        }
    }

    private BigDecimal previousTarget;
    private String previousLanguage = "";
    private boolean previousShopGambling;
    private String exact = ":", target = ":";
    private float from, to;
    private long started;
    private boolean initialized;

    Frame frame(BigInteger value, BigInteger counting, ToIntFunction<String> measure, int right, int budget, long now) {
        return frame(value,counting,"en_us",measure,right,budget,now);
    }

    Frame frame(BigInteger value, BigInteger counting, String languageTag, ToIntFunction<String> measure,
                int right, int budget, long now) {
        return namedFrame(value == null ? null : new BigDecimal(value, 2),
                counting == null ? null : new BigDecimal(counting, 2), languageTag, measure, right, budget, now, null);
    }

    Frame shopGamblingFrame(BigInteger value, BigInteger counting, String languageTag, ToIntFunction<String> measure,
                            int right, int budget, long now) {
        return formattedFrame(value == null ? null : new BigDecimal(value, 2),
                counting == null ? null : new BigDecimal(counting, 2), languageTag, measure, right, budget, now, true);
    }

    Frame namedFrame(BigDecimal value, String languageTag, ToIntFunction<String> measure, int right, int budget, long now) {
        return namedFrame(value, null, languageTag, measure, right, budget, now, null);
    }

    Frame namedFrame(BigDecimal value, String languageTag, ToIntFunction<String> measure, int right, int budget, long now,
                     String narrowLabel) {
        return namedFrame(value, null, languageTag, measure, right, budget, now, narrowLabel);
    }

    Frame namedFrame(BigDecimal value, BigDecimal counting, String languageTag, ToIntFunction<String> measure,
                     int right, int budget, long now, String narrowLabel) {
        // narrowLabel is kept for compatibility with earlier badge call sites, but cannot override the precision contract.
        return formattedFrame(value,counting,languageTag,measure,right,budget,now,false);
    }

    private Frame formattedFrame(BigDecimal value, BigDecimal counting, String languageTag, ToIntFunction<String> measure,
                                 int right, int budget, long now, boolean shopGambling) {
        if (value == null) {
            previousTarget = null;
            exact = target = ":";
        } else if (!value.equals(previousTarget) || !java.util.Objects.equals(languageTag,previousLanguage)
                || previousShopGambling != shopGambling) {
            previousTarget = value;
            previousLanguage = languageTag;
            previousShopGambling = shopGambling;
            exact = BalanceAmounts.exact(value);
            target = shown(value, languageTag, shopGambling);
        }
        float width = animateWidth(Math.min(budget, measure.applyAsInt(target) + PAD * 2), budget, now);
        String number = target;
        if (value != null && counting != null && counting.compareTo(value) != 0) {
            number = shown(counting, languageTag, shopGambling);
        }
        return new Frame(number, right - width, right);
    }

    private static String shown(BigDecimal amount, String languageTag, boolean shopGambling) {
        return shopGambling ? BalanceAmounts.shopGamblingBadge(amount, languageTag, BalanceDisplay::translate)
                : BalanceAmounts.badge(amount, languageTag, BalanceDisplay::translate);
    }

    private static String translate(String key, String value) {
        return net.minecraft.network.chat.Component.translatable(key, value).getString();
    }

    String exact() { return exact; }

    private float animateWidth(int preferred, int budget, long now) {
        if (!initialized) {
            from = to = preferred;
            initialized = true;
        } else if (preferred != to) {
            from = widthAt(now);
            to = preferred;
            started = now;
        }
        return Math.max(0, Math.min(budget, widthAt(now)));
    }

    private float widthAt(long now) {
        return (float) (from + (to - from) * GamblingLayout.ease((now - started) / (double) DURATION));
    }
}

package com.sss.gambling;

import com.sss.cryptoeconomy.AmountDenominations;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.function.ToIntFunction;

final class BalanceDisplay {
    static final int PAD = 7;
    static final int HEIGHT = 18;
    static final int LABEL_GAP = 8;
    private static final long DURATION = 200;
    private static final BigDecimal TRILLION = new BigDecimal("1000000000000");

    record Frame(String number, float left, int right) {
        boolean contains(int mx, int my, int top) {
            return mx >= left && mx < right && my >= top && my < top + HEIGHT;
        }

        float scaleToFit(int textWidth) {
            return Math.max(0, Math.min(1, (right - left - PAD * 2) / Math.max(1, textWidth)));
        }
    }

    private String exact = "…", compact = "…", display = "…";
    private BigInteger previousTarget;
    private BigDecimal previousNamedTarget;
    private String previousNamedLanguage = "";
    private String namedExact = ":", namedCompact = ":";
    private int exactWidth, compactWidth;
    private float from, to;
    private long started;
    private boolean initialized;

    Frame frame(BigInteger value, BigInteger counting, ToIntFunction<String> measure, int right, int budget, long now) {
        if (value != null && !value.equals(previousTarget)) {
            previousTarget = value;
            exact = UsdtAmounts.exact(value);
            compact = scientific(value);
            exactWidth = measure.applyAsInt(exact);
            compactWidth = measure.applyAsInt(compact);
        }
        int limit = Math.max(0, budget - PAD * 2);
        String target = value == null ? fit("…", "", limit, measure)
                : exactWidth <= limit ? exact : compactWidth <= limit ? compact : fit("…", "", limit, measure);
        float width = animateWidth(Math.min(budget, measure.applyAsInt(target) + PAD * 2), budget, now);
        float interior = width - PAD * 2;
        String next = counting != null && !counting.equals(value) && counting.bitLength() <= 256
                ? UsdtAmounts.exact(counting) : target;
        if (measure.applyAsInt(next) <= interior) display = next;
        else if (measure.applyAsInt(target) <= interior) display = target;
        else if (measure.applyAsInt(display) > interior) display = fit(compact, "", (int) interior, measure);
        return new Frame(display, right - width, right);
    }

    Frame namedFrame(BigDecimal value, String languageTag, ToIntFunction<String> measure, int right, int budget, long now) {
        return namedFrame(value, languageTag, measure, right, budget, now, null);
    }

    Frame namedFrame(BigDecimal value, String languageTag, ToIntFunction<String> measure, int right, int budget, long now,
                     String narrowLabel) {
        return namedFrame(value, null, languageTag, measure, right, budget, now, narrowLabel);
    }

    Frame namedFrame(BigDecimal value, BigDecimal counting, String languageTag, ToIntFunction<String> measure,
                     int right, int budget, long now, String narrowLabel) {
        if (value != null && (!value.equals(previousNamedTarget) || !languageTag.equals(previousNamedLanguage))) {
            previousNamedTarget = value;
            previousNamedLanguage = languageTag;
            var cents = value.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toBigIntegerExact();
            namedExact = UsdtAmounts.exact(cents);
            namedCompact = value.abs().compareTo(TRILLION) < 0
                    ? namedExact : AmountDenominations.format(value, languageTag, 2);
        }
        exact = value == null ? ":" : namedExact;
        String target = value == null ? ":" : namedCompact;
        int available = Math.max(0, budget - PAD * 2);
        // Only callers that explicitly allow compact labels can change the narrow display.
        if (value != null && narrowLabel != null && measure.applyAsInt(target) > available
                && measure.applyAsInt(narrowLabel) < measure.applyAsInt(target)) target = narrowLabel;
        float width = animateWidth(Math.min(budget, measure.applyAsInt(target) + PAD * 2), budget, now);
        String number = target;
        if (value != null && counting != null) {
            var cents = counting.movePointRight(2).toBigIntegerExact();
            var actualCents = value.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toBigIntegerExact();
            if (!cents.equals(actualCents)) {
                number = counting.abs().compareTo(TRILLION) < 0
                        ? UsdtAmounts.exact(cents) : AmountDenominations.format(counting, languageTag, 2);
            }
        }
        return new Frame(number, right - width, right);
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
        return Math.min(budget, widthAt(now));
    }

    private float widthAt(long now) {
        return (float) (from + (to - from) * GamblingLayout.ease((now - started) / (double) DURATION));
    }

    private static String fit(String exact, String compact, int width, ToIntFunction<String> measure) {
        if (measure.applyAsInt(exact) <= width) return exact;
        if (!compact.isEmpty() && measure.applyAsInt(compact) <= width) return compact;
        if (width >= measure.applyAsInt("…")) return "…";
        return "";
    }

    static String scientific(BigInteger value) {
        if(value.signum()==0)return "0";
        String digits = value.abs().toString();
        int tail = Math.min(3, digits.length());
        String fraction = digits.substring(1, tail);
        while (fraction.endsWith("0")) fraction = fraction.substring(0, fraction.length() - 1);
        String mantissa = digits.substring(0, 1) + (fraction.isEmpty() ? "" : "." + fraction);
        return (value.signum() < 0 ? "-" : "") + mantissa + "e" + (digits.length() - 3);
    }
}

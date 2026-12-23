package com.sss.cryptoeconomy.realty;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Client-side pixel scroll and compact labels; authoritative material values are untouched. */
final class RealtyMaterialsScroll {
    private double position, target;
    private long last;
    private static double clamp(double x, int max) { return Math.min(Math.max(0, max), Math.max(0, x)); }
    int limit(int max) {
        position = clamp(position, max);
        target = clamp(target, max);
        return (int)Math.round(position);
    }
    int jump(int value, int max) { position = target = clamp(value, max); return (int)position; }
    int sample(long now, int max) {
        limit(max);
        double dt = Math.max(0L, now - last) / 1e6;
        last = now;
        position = target + (position - target) * Math.exp(-dt / 65.0);
        if (Math.abs(position - target) < .02) position = target;
        return (int)Math.round(position);
    }
    void move(double pixels, long now, int max) {
        if (!Double.isFinite(pixels)) return;
        sample(now, max);
        target = clamp(target + pixels, max);
    }
    static String count(int n, boolean ru) {
        return compact(BigDecimal.valueOf(n), ru, Integer.toString(n), "");
    }
    static String price(long cents, boolean ru, String full) {
        return compact(BigDecimal.valueOf(cents, 2), false, full, " USDT");
    }
    private static String compact(BigDecimal n, boolean ru, String full, String unit) {
        if (n.abs().compareTo(BigDecimal.valueOf(10000)) < 0) return full;
        String[] suffix = {"", "K", "M", "B", "T", "Q"};
        int i = 0;
        while (n.abs().compareTo(BigDecimal.valueOf(1000)) >= 0 && i < suffix.length-1) {
            n = n.movePointLeft(3);
            i++;
        }
        n = n.setScale(2, RoundingMode.HALF_UP);
        if (n.abs().compareTo(BigDecimal.valueOf(1000)) >= 0 && i < suffix.length-1) {
            n = n.movePointLeft(3); i++;
        }
        String v = n.stripTrailingZeros().toPlainString();
        return (ru ? v.replace('.', ',') : v) + suffix[i] + unit;
    }
}

package com.sss.cryptoeconomy.client;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;

/** Client-only animation between confirmed balance snapshots. */
public final class BalanceMotion {
    private static final long DURATION_MS = 260;
    private static final BigInteger STEPS = BigInteger.valueOf(1000);
    private BigInteger from, target;
    private BigDecimal targetAmount;
    private long started;

    public void accept(BigDecimal amount, long now) {
        if (amount == null) {
            from = target = null;
            targetAmount = null;
            return;
        }
        BigInteger cents = amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toBigIntegerExact();
        if (cents.equals(target)) return;
        from = target == null ? cents : centsAt(now);
        target = cents;
        targetAmount = new BigDecimal(cents, 2);
        started = now;
    }

    public BigDecimal amountAt(long now) {
        if (target == null) return null;
        BigInteger cents = centsAt(now);
        return cents == target ? targetAmount : new BigDecimal(cents, 2);
    }

    private BigInteger centsAt(long now) {
        if (now - started >= DURATION_MS || from.equals(target)
                || from.bitLength() > 256 || target.bitLength() > 256) return target;
        double progress = Math.max(0, now - started) / (double) DURATION_MS;
        double remaining = 1 - progress;
        long step = (long) ((1 - remaining * remaining * remaining) * 1000);
        return from.add(target.subtract(from).multiply(BigInteger.valueOf(step)).divide(STEPS));
    }
}

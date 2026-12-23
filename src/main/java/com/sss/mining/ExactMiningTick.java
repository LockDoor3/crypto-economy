package com.sss.mining;

import java.math.BigDecimal;
import java.util.concurrent.atomic.AtomicReferenceArray;

/** Runtime-only caches of pure decimal operations. No wallet state, elapsed ticks or accrued work is cached. */
final class ExactMiningTick {
    private ExactMiningTick() {}
    private record Rate(String text, BigDecimal multiplier, BigDecimal amount) {}
    static final class Rates {
        private final AtomicReferenceArray<Rate> byCoin;
        Rates(int count) { byCoin = new AtomicReferenceArray<>(count); }
        BigDecimal get(int coin, String configured) {
            return get(coin, configured, BigDecimal.ONE);
        }
        // Inputs are checked by the server config. Apply the multiplier to NEW work, never to the payout balance.
        BigDecimal get(int coin, String configured, BigDecimal multiplier) {
            var entry = byCoin.get(coin);
            if (entry != null && configured.equals(entry.text())
                    && (entry.multiplier() == multiplier || entry.multiplier().compareTo(multiplier) == 0)) return entry.amount();
            var base = new BigDecimal(configured);
            var scaled = multiplier.compareTo(BigDecimal.ONE) == 0 ? base : base.multiply(multiplier.stripTrailingZeros());
            byCoin.set(coin, new Rate(configured, multiplier, scaled));
            return scaled;
        }
    }

    /** Per rig, accessed by its owning server thread. A change to rate/actual wear-limited hash takes effect this tick. */
    static final class Product {
        private BigDecimal rate, result;
        private long hash;
        BigDecimal get(BigDecimal current, long actual) {
            if (current != rate || actual != hash) {
                result = current.multiply(BigDecimal.valueOf(actual));
                rate = current;
                hash = actual;
            }
            return result;
        }
    }
}

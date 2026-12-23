package com.sss.gambling;

import java.math.BigInteger;
import java.util.random.RandomGenerator;

final class PlinkoRules {
    static final int MIN_ROWS = 8, MAX_ROWS = 16, DEFAULT_ROWS = 12, DIFFICULTIES = 4;
    static final int SINGLE_LIMIT = 30, MASS_BALLS = 100, MASS_COST = 99, INTERVAL_MS = 200, STAGGER_MS = 20;
    // Tenths of a multiplier, from the center to the outermost slot. Rows 8–16; Low through Expert.
    private static final int[][][] HALF = {
        {{5, 7, 15, 30, 40}, {3, 4, 13, 53, 150}, {2, 2, 6, 46, 549}, {1, 1, 3, 43, 748}},
        {{5, 8, 21, 47, 53}, {3, 4, 21, 96, 200}, {2, 2, 11, 102, 800}, {1, 1, 6, 95, 1253}},
        {{5, 6, 13, 24, 48, 59}, {3, 3, 10, 34, 106, 271}, {2, 2, 4, 29, 146, 1152}, {1, 1, 2, 19, 134, 2298}},
        {{5, 7, 16, 37, 70, 73}, {3, 4, 13, 57, 165, 337}, {2, 2, 6, 52, 273, 1701}, {1, 1, 3, 34, 244, 4297}},
        {{5, 6, 11, 20, 38, 65, 80}, {3, 3, 7, 26, 74, 167, 440}, {2, 2, 3, 18, 89, 329, 2500}, {1, 1, 1, 11, 67, 307, 8000}},
        {{5, 7, 13, 29, 53, 88, 95}, {3, 3, 10, 39, 117, 274, 549}, {2, 2, 4, 30, 155, 578, 3500}, {1, 1, 2, 17, 117, 548, 15000}},
        {{5, 6, 10, 17, 32, 50, 82, 120}, {3, 3, 6, 20, 53, 125, 253, 703}, {2, 2, 3, 12, 57, 210, 635, 4897}, {6, 6, 6, 6, 9, 27, 74, 28000}},
        {{5, 6, 12, 25, 44, 76, 113, 141}, {3, 3, 8, 28, 84, 195, 403, 898}, {2, 2, 4, 18, 95, 353, 1030, 7000}, {2, 2, 4, 10, 51, 239, 824, 53000}},
        {{5, 6, 9, 15, 27, 48, 69, 96, 160}, {5, 5, 6, 13, 34, 79, 154, 281, 1100}, {1, 1, 1, 9, 44, 165, 479, 1203, 10000}, {1, 1, 1, 4, 26, 115, 418, 1198, 100000}}
    };

    static boolean valid(int rows, int difficulty) {
        return rows >= MIN_ROWS && rows <= MAX_ROWS && difficulty >= 0 && difficulty < DIFFICULTIES;
    }

    static int units(int rows, int difficulty, int slot) {
        return HALF[rows - MIN_ROWS][difficulty][rows / 2 - Math.min(slot, rows - slot)];
    }

    static int[] table(int rows, int difficulty) {
        int[] values = new int[rows + 1];
        for (int i = 0; i <= rows; i++) values[i] = units(rows, difficulty, i);
        return values;
    }

    static int trajectory(int rows, RandomGenerator rng) { return rng.nextInt(1 << rows); }
    static int slot(int path) { return Integer.bitCount(path); }
    static int duration(int rows) { return 2400 + 250 * (rows - MIN_ROWS); }

    static long payout(long stake, int units) { return GamblingRules.multiply(stake, units, 10); }
    static long cost(long stake, boolean mass) { return Math.multiplyExact(stake, mass ? MASS_COST : 1L); }

    static long maximumStake(long global, BigInteger balance, int rows, int difficulty, boolean mass) {
        return maximumStake(global, balance, BigInteger.ZERO, rows, difficulty, mass);
    }

    static long maximumStake(long global, BigInteger balance, BigInteger reserved, int rows, int difficulty, boolean mass) {
        if (!valid(rows, difficulty)) return 0;
        int costFactor = mass ? MASS_COST : 1;
        int maxPayout = units(rows, difficulty, 0) * (mass ? MASS_BALLS : 1);
        long cap = BigInteger.valueOf(Long.MAX_VALUE).multiply(BigInteger.TEN)
                .divide(BigInteger.valueOf(maxPayout)).longValueExact();
        BigInteger headroom = GamblingWagers.MAX_BALANCE.subtract(balance).subtract(reserved);
        if (headroom.signum() < 0) return 0;
        int netUnits = maxPayout - 10 * costFactor;
        if (netUnits > 0) cap = headroom.multiply(BigInteger.TEN).divide(BigInteger.valueOf(netUnits))
                .min(BigInteger.valueOf(cap)).longValueExact();
        return balance.max(BigInteger.ZERO).divide(BigInteger.valueOf(costFactor))
                .min(BigInteger.valueOf(Math.min(cap, global == 0 ? Long.MAX_VALUE : global / costFactor))).longValueExact();
    }

    static int intensity(long paid, long cost) {
        if (cost <= 0) return 0;
        long whole = paid / cost;
        return whole >= 1000 ? 3 : whole >= 200 ? 2 : whole >= 50 ? 1 : 0;
    }

    private PlinkoRules() {}
}

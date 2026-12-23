package com.sss.cryptoeconomy.realty;

/** New construction terms. The original size-based prices and paces only apply to legacy orders. */
enum RealtySpeed {
    SLOW(500, 4), NORMAL(1_500, 10), FAST(3_500, 50), VERY_FAST(7_500, 200), INSTANT(15_000, 0);

    private final long cents;
    private final int blocksPerSecond;

    RealtySpeed(long cents, int blocksPerSecond) {
        this.cents = cents;
        this.blocksPerSecond = blocksPerSecond;
    }

    static final long PREVIOUS_FAST_CENTS = 3_000;

    long cents() { return cents; }
    boolean matchesFrozenRate(long rate){return rate==cents||this==FAST&&rate==PREVIOUS_FAST_CENTS;}

    /** Zero means immediately eligible bounded dispatches, not a rate of zero. */
    int blocksPerSecond() { return blocksPerSecond; }
}

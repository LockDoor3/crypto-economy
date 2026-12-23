package com.sss.cryptoeconomy.realty;

/** Virtual-USDT cents per new block, chosen once from the original imported solid grid. */
record RealtyLabor(long normal, long fast) {
    private static final RealtyLabor SMALL = new RealtyLabor(100, 500);
    private static final RealtyLabor MEDIUM = new RealtyLabor(150, 750);

    private static final RealtyLabor LARGE = new RealtyLabor(900, 5_000);
    static final int LARGE_BLOCKS = 1_000_000;
    static final int LARGE_NORMAL_RATE = 250, LARGE_FAST_RATE = 750;

    static RealtyLabor forOriginalBlocks(int originalBlocks) {
        if (originalBlocks < 0) throw new IllegalArgumentException("Invalid schematic block count");
        return originalBlocks < 100_000 ? SMALL : originalBlocks < LARGE_BLOCKS ? MEDIUM : LARGE; // Import bounds remain independent.
    }

    /** Job checkpoints freeze the per-block tariff and fast flag. Never infer speed from remaining work.
     * Legacy quotes (including unknown pricing) keep legacy speed; both new tariffs are distinct. */
    static int speedForFrozenRate(long cents, boolean fastMode) {
        if (cents == LARGE.centsPerBlock(fastMode)) return fastMode ? LARGE_FAST_RATE : LARGE_NORMAL_RATE;
        return fastMode ? RealtyQuote.FAST_BLOCKS_PER_SECOND : RealtyQuote.NORMAL_BLOCKS_PER_SECOND;
    }

    /** Recognized frozen normal rates only; never guess a tier from unfinished block counts. */
    static long fastRateForOrdinary(long rate) {
        if (rate == SMALL.normal()) return SMALL.fast();
        if (rate == MEDIUM.normal()) return MEDIUM.fast();
        if (rate == LARGE.normal()) return LARGE.fast();
        return 0L;
    }

    long centsPerBlock(boolean fastMode) { return fastMode ? fast : normal; }
}

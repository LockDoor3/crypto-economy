package com.sss.cryptoeconomy.realty;

/** Server-tick scheduler. Its allowances are upper bounds, never a promise to alter the world. */
final class RealtyBuildPace {
    static final int TICKS_PER_SECOND = 20;
    static final int MAX_BLOCKS_PER_DISPATCH = RealtyLabor.LARGE_FAST_RATE;
    static final long MAX_BATCH_NANOS = 4_000_000L;

    private final int rate, interval;
    private final boolean immediate;
    private int fraction, nextTick;
    private boolean started;

    RealtyBuildPace(int blocksPerSecond) {
        if (blocksPerSecond <= 0 || blocksPerSecond > MAX_BLOCKS_PER_DISPATCH)
            throw new IllegalArgumentException("Unbounded construction pace");
        rate = blocksPerSecond;
        interval = rate <= 100 ? 1 : rate <= 200 ? 5 : 20;
        immediate = false;
    }

    RealtyBuildPace(RealtySpeed speed) {
        rate = speed.blocksPerSecond();
        immediate = speed == RealtySpeed.INSTANT;
        interval = speed == RealtySpeed.VERY_FAST ? TICKS_PER_SECOND : 1;
    }

    /** Ideal time at 20 TPS. Chunk/material waits and per-tick time caps can make it longer. */
    static long previewSeconds(long operations,RealtySpeed speed){
        if(operations<=0)return 0;
        long rate=speed==RealtySpeed.INSTANT?(long)TICKS_PER_SECOND*MAX_BLOCKS_PER_DISPATCH:speed.blocksPerSecond();
        return 1+(operations-1)/rate;
    }

    boolean batched() { return immediate || interval > 1; }

    void resetForResume() { started = false; fraction = 0; }

    int dispatch(int tick) {
        if (!started) {
            nextTick = tick + interval - 1;
            started = true;
        }
        // Subtraction permits the int tick counter to wrap; an appointment is at most 20 ticks away.
        if (tick - nextTick < 0) return 0;
        nextTick = tick + interval; // never accumulate full dispatches across a pause
        if (immediate) return MAX_BLOCKS_PER_DISPATCH;
        int allowance = interval * rate + fraction;
        fraction = allowance % TICKS_PER_SECOND;
        return allowance / TICKS_PER_SECOND;
    }

    /** At least one attempted state change per eligible batch; no second one after the time quota. */
    boolean withinTime(int previousAttempts, long elapsedNanos) {
        return !batched() || previousAttempts == 0 || elapsedNanos < MAX_BATCH_NANOS;
    }
}

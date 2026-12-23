package com.sss.gambling;

final class SpinAnimation {
    static final int NORMAL_MS = 5_000;
    static final int FAST_MS = 3_000;

    static int duration(boolean fast) {
        return fast ? FAST_MS : NORMAL_MS;
    }

    static double progress(double elapsedFraction) {
        double remaining = 1 - Math.max(0, Math.min(1, elapsedFraction));
        // A quadratic tail keeps the final approach visible, with zero velocity at the stop.
        return 1 - remaining * remaining * (0.28 + 0.72 * remaining);
    }

    static double reelProgress(double elapsedFraction, int duration) {
        if (duration != NORMAL_MS) return progress(elapsedFraction);
        double t = Math.max(0, Math.min(1, elapsedFraction)), remaining = 1 - t;
        // Move farther early, but keep the slow final approach and exact end time.
        return progress(t + .70 * t * remaining * remaining);
    }

    private SpinAnimation() {}
}

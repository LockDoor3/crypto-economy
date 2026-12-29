package com.sss.gambling;

/** Presentation state for one Crash chart. Values here never determine a wager or settlement. */
final class GamblingCrashChartFrame {
    static final int INITIAL_CEILING = 4;
    private static final int[] CRASH_GRID_STEPS = {1, 2, 5, 10, 20, 25, 50, 100, 200, 250};

    private long crashFrame;
    private boolean crashWasRunning;
    private double crashVisual = 100, crashCeiling = INITIAL_CEILING;
    private double multiplier, ceiling;
    private int step;

    void reset() { crashFrame = 0; }
    double lastVisualOr(double fallback) { return crashFrame != 0 ? crashVisual : fallback; }
    double visual() { return crashVisual; }
    double multiplier() { return multiplier; }
    double ceiling() { return ceiling; }
    int gridStep() { return step; }

    void advance(int at, boolean continued, double playbackVisual, boolean active,
                 long now, boolean animated, int maxMultiplier) {
        boolean reset = !animated || crashFrame == 0 || active && !crashWasRunning;
        double frameBlend = reset ? 1 : -Math.expm1(-Math.max(0, now - crashFrame) / 55.0);
        if (continued) {
            crashVisual = playbackVisual;
        } else if (reset) {
            crashVisual = at;
        } else {
            crashVisual += (at - crashVisual) * frameBlend;
        }
        crashWasRunning = active;
        crashFrame = now;

        multiplier = Math.max(1, crashVisual / 100);
        double scaleMultiplier = continued ? multiplier : Math.max(multiplier, at / 100.0);
        double requiredStep = (scaleMultiplier - 1) / 3;
        step = maxMultiplier / 4;
        for (int candidate : CRASH_GRID_STEPS) {
            if (candidate < requiredStep) continue;
            step = candidate;
            break;
        }
        double targetCeiling = crashCeilingTarget(scaleMultiplier, step);
        crashCeiling = reset ? targetCeiling : crashCeiling + (targetCeiling - crashCeiling) * frameBlend;
        ceiling = Math.min(maxMultiplier, Math.max(multiplier + .01, crashCeiling));
    }

    private static double crashCeilingTarget(double multiplier, int step) {
        if (step > 2) return step * 4;
        // Open up headroom before the curve reaches 4x, without snapping from 4x to 8x.
        double zoom = Math.max(0, Math.min(1, (multiplier - 3) / 3));
        double blend = zoom * zoom * (3 - 2 * zoom);
        return INITIAL_CEILING + (8 - INITIAL_CEILING) * blend;
    }
}

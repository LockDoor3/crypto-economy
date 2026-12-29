package com.sss.gambling;

/** Deterministic UI-only animation checks; no game client, wall clock or economy required. */
public final class GamblingCrashChartFrameTest {
    private static void equal(double actual, double expected) {
        if (Math.abs(actual - expected) > 1e-10 || !Double.isFinite(actual))
            throw new AssertionError("expected " + expected + ", got " + actual);
    }

    public static void main(String[] args) {
        var frame = new GamblingCrashChartFrame();
        equal(frame.lastVisualOr(123), 123);
        frame.advance(100, false, 0, true, 1000, true, 1000);
        equal(frame.lastVisualOr(-1), 100);
        equal(frame.multiplier(), 1);
        equal(frame.ceiling(), 4);
        equal(frame.gridStep(), 1);

        // A 55 ms step is one exponential time constant. HUD updates must not snap.
        frame.advance(300, false, 0, true, 1055, true, 1000);
        equal(frame.lastVisualOr(-1), 100 + 200 * -Math.expm1(-1));
        double held = frame.lastVisualOr(-1);
        frame.advance(450, false, 0, true, 1055, true, 1000);
        equal(frame.lastVisualOr(-1), held);
        frame.advance(500, false, 0, true, 1054, true, 1000);
        equal(frame.lastVisualOr(-1), held);

        // Cash-out replay follows playback rather than the current wager/state.
        frame.advance(1000, true, 730, false, 1100, true, 1000);
        equal(frame.multiplier(), 7.3);
        frame.advance(160, false, 0, true, 1101, true, 1000);
        equal(frame.multiplier(), 1.6); // starting a new game snaps to its own state
        frame.reset();
        equal(frame.lastVisualOr(432), 432);

        // Disabling animations must snap both the multiplier and the grid scale.
        frame.advance(450, false, 0, false, 2200, false, 1000);
        equal(frame.multiplier(), 4.5);
        equal(frame.gridStep(), 2);
        equal(frame.ceiling(), 6);
        frame.advance(800, false, 0, false, 2201, false, 1000);
        equal(frame.gridStep(), 5);
        equal(frame.ceiling(), 20);
        frame.advance(100000, false, 0, false, 2202, false, 1000);
        equal(frame.ceiling(), 1000);
    }
}

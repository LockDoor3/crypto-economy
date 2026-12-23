package com.sss.gambling;

/** Client-only playback of a settled Crash round. No balance or wager state is changed here. */
record CrashPlayback(long started, double from, int point, double duration) {
    static final double CRASH_POST_CASHOUT_SPEED = 3.0;

    static CrashPlayback begin(long now, double displayed, int point) {
        double from = Math.max(100, Math.min(displayed, point));
        double duration = (GamblingRules.crashTimeAt(point) - GamblingRules.crashTimeAt(from)) / CRASH_POST_CASHOUT_SPEED;
        return new CrashPlayback(now, from, point, duration);
    }

    boolean playing(long now) { return now - started < duration; }

    double multiplier(long now) {
        if (!playing(now)) return point;
        double progress = Math.max(0, now - started) / duration;
        return Math.min(point, from * Math.pow(point / from, progress));
    }
}

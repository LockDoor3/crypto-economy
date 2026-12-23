package com.sss.gambling;

final class ResultGlowAnimation {
    static final int DURATION = 500;
    private long started;
    private int game;
    private int outcome;

    void start(GamblingNetwork.Result result, long now) {
        game = result.game();
        started = now;
        outcome = result.outcome();
    }

    int color() {
        var theme = GamblingTheme.palette();
        return outcome > 0 ? theme.winGlow() : outcome < 0 ? theme.lossGlow() : theme.accent;
    }

    float amount(int game, long now, boolean animated) {
        return !animated || this.game != game || started == 0 ? 0 : intensity(now - started);
    }

    static float intensity(long elapsed) {
        if (elapsed < 0 || elapsed >= DURATION) return 0;
        if (elapsed < 100) return (float) GamblingTheme.ease(elapsed / 100.0);
        if (elapsed <= 200) return 1;
        double remaining = (DURATION - elapsed) / 300.0;
        return (float) (remaining * remaining * (3 - 2 * remaining));
    }
}


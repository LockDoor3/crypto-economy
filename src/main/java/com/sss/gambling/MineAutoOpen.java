package com.sss.gambling;

import java.util.random.RandomGenerator;

final class MineAutoOpen {
    static final int TILE_ANIMATION_MS = 500;
    private int remaining, pendingCell = -1, interval;
    private long sentAt, nextAt;

    boolean active() { return remaining > 0 || pendingCell >= 0; }

    void start(int count, int closed, int delay, long now) {
        if (active()) return;
        remaining = Math.max(0, Math.min(count, closed));
        interval = Math.max(TILE_ANIMATION_MS, delay);
        nextAt = now;
    }

    void stop() {
        remaining = 0;
        pendingCell = -1;
    }

    int next(int revealed, long now, RandomGenerator randomness) {
        if (remaining == 0 || pendingCell >= 0 || now < nextAt) return -1;
        int closed = ((1 << GamblingRules.MINE_CELLS) - 1) & ~revealed;
        if (closed == 0) {
            stop();
            return -1;
        }
        int pick = randomness.nextInt(Integer.bitCount(closed));
        while (pick-- > 0) closed &= closed - 1;
        pendingCell = Integer.numberOfTrailingZeros(closed);
        --remaining;
        sentAt = now;
        return pendingCell;
    }

    void confirm(boolean roundActive, int revealed, boolean rejected, long now) {
        if (!roundActive || rejected) {
            stop();
        } else if (pendingCell >= 0 && (revealed & (1 << pendingCell)) != 0) {
            pendingCell = -1;
            nextAt = Math.max(sentAt + interval, now + TILE_ANIMATION_MS);
        }
    }
}


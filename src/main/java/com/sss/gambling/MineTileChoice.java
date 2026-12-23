package com.sss.gambling;

import java.util.UUID;
import java.util.random.RandomGenerator;

final class MineTileChoice {
    private static final int ALL_TILES = (1 << GamblingRules.MINE_CELLS) - 1;

    private MineTileChoice() {}

    static boolean matchesRound(UUID requested, UUID active, UUID pending, GamblingNetwork.MineBoard board) {
        return active != null && board.active() && active.equals(requested)
                && active.equals(pending) && active.equals(board.roundId());
    }

    static int choose(int revealed, RandomGenerator random) {
        int closed = ALL_TILES & ~revealed;
        if (closed == 0) return -1;
        int offset = random.nextInt(Integer.bitCount(closed));
        while (offset-- > 0) closed &= closed - 1;
        return Integer.numberOfTrailingZeros(closed);
    }
}

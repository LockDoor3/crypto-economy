package com.sss.gambling;

import java.util.UUID;

public final class MinesRevealTest {
    public static void main(String[] args) {
        int mineMask = (1 << 2) | (1 << 7) | (1 << 22);
        int safePicks = (1 << 5) | (1 << 16);
        var active = new GamblingNetwork.MineBoard(3, safePicks, 2, mineMask, 5000, 8000, true, UUID.randomUUID());
        check(active.visibleMines() == 0 && active.exploded() == -1, "active rounds never expose bombs or an explosion");
        var cashout = active.settled(8000, -1, mineMask, true);
        check(!cashout.active() && cashout.visibleMines() == mineMask && cashout.exploded() == -1,
                "recorded cashout shows all mines without an explosion");
        check(cashout.revealed() == safePicks && cashout.wager() == 5000 && cashout.payout() == 8000
                && cashout.roundId().equals(GamblingNetwork.MineBoard.EMPTY.roundId()), "finished board preserves picks and money");
        var loss = active.settled(0, 2, mineMask, true);
        check(loss.visibleMines() == mineMask && loss.exploded() == 2, "recorded losses still show the exploded cell");
        var abandoned = active.settled(0, -1, mineMask, true);
        check(abandoned.visibleMines() == 0 && abandoned.exploded() == -1, "abandoned rounds never reveal the board");
        var failedCashout = active.settled(8000, -1, mineMask, false);
        check(failedCashout.visibleMines() == 0 && failedCashout.exploded() == -1,
                "no mine information before cashout commits");
        var failedLoss = active.settled(0, 2, mineMask, false);
        check(failedLoss.visibleMines() == 0 && failedLoss.exploded() == -1,
                "failed settlement never exposes an explosive cell");
    }

    private static void check(boolean passed, String label) {
        if (!passed) throw new AssertionError(label);
    }
}

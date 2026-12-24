package com.sss.gambling;

import com.sss.cryptoexchange.economy.GameWallet.ReceiptStatus;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import java.util.UUID;
import java.util.function.Consumer;
import static com.sss.gambling.GamblingNetwork.*;

/** Recovery of the existing Crash/Mines stake. Unknown ledger state is never a missing receipt. */
final class GamblingPending {
    interface Receipts {
        ReceiptStatus status(UUID round, String phase);
        boolean credit(UUID round, long cents);
    }

    static void remember(CompoundTag pending, Result result) {
        var terminal = new CompoundTag();
        terminal.putInt("game", result.game());
        terminal.putLong("payout", result.payout());
        terminal.putInt("detail", result.detail());
        terminal.putLong("reached", result.minesReachedPayout());
        terminal.putLong("completed", result.completedAt() > 0 ? result.completedAt() : System.currentTimeMillis());
        terminal.putInt("point", result.finalCrash());
        pending.put("resolved", terminal);
    }

    static boolean recover(CompoundTag player, Receipts wallet, Consumer<Result> record) {
        var pending = player.getCompoundOrEmpty("pending");
        if (!com.sss.cryptoeconomy.PortNbt.hasUuid(pending,"id")) return true;
        UUID round = com.sss.cryptoeconomy.PortNbt.uuid(pending,"id");
        long wager = pending.getLongOr("wager", 0L);
        ReceiptStatus stake = wallet.status(round, "stake");
        if (stake == ReceiptStatus.UNAVAILABLE) return false;
        if (stake == ReceiptStatus.APPLIED) {
            if (com.sss.cryptoeconomy.PortNbt.contains(pending,"resolved", Tag.TAG_COMPOUND)) {
                var t = pending.getCompoundOrEmpty("resolved");
                var result = new Result(round, t.getIntOr("game", 0), wager, t.getLongOr("payout", 0L),
                        t.getIntOr("detail", 0), t.getLongOr("reached", 0L), t.getLongOr("completed", 0L), t.getIntOr("point", 0));
                if ((result.game() != CRASH && result.game() != MINES) || wager <= 0 || result.payout() < 0
                        || !wallet.credit(round, result.payout())) return false;
                record.accept(result); // The ledger and player history both recognize this round ID.
            } else {
                ReceiptStatus terminal = wallet.status(round, "terminal");
                if (terminal == ReceiptStatus.UNAVAILABLE) return false;
                if (terminal == ReceiptStatus.ABSENT && (wager <= 0 || !wallet.credit(round, wager))) return false;
            }
        }
        player.remove("pending");
        return true;
    }

    private GamblingPending() {}
}

package com.sss.gambling;

import static com.sss.gambling.GamblingNetwork.*;
import static com.sss.cryptoexchange.economy.GameWallet.ReceiptStatus.*;
import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.GameWallet.ReceiptStatus;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.nbt.CompoundTag;

public final class GamblingReceiptRecoveryTest {
    private static final UUID ROUND = UUID.fromString("12345678-0000-0000-0000-111122223333");
    private static final class Book implements GamblingPending.Receipts {
        ReceiptStatus stake = APPLIED, terminal = ABSENT;
        boolean writable = true;
        long paid = -1;
        int writes;
        public ReceiptStatus status(UUID id, String phase) { check(id.equals(ROUND)); return phase.equals("stake") ? stake : terminal; }
        public boolean credit(UUID id, long value) {
            check(id.equals(ROUND));
            if (!writable) return false;
            if (terminal == APPLIED) return paid == value;
            if (terminal != ABSENT) return false;
            terminal = APPLIED; paid = value; writes++; return true;
        }
    }

    private static CompoundTag player() {
        var p = new CompoundTag(); var pending = new CompoundTag();
        com.sss.cryptoeconomy.PortNbt.putUuid(pending,"id", ROUND); pending.putLong("wager", 100); p.put("pending", pending); return p;
    }
    private static void check(boolean ok) { if (!ok) throw new AssertionError("Receipt recovery invariant"); }

    public static void main(String[] args) {
        PlinkoSeriesCooldownTest.verify();
        try { GamblingRoundJournalTest.verify(); } catch (Exception failure) { throw new AssertionError(failure); }
        check(GameWallet.receiptStatus(null, ROUND, ROUND) == UNAVAILABLE);
        for (ReceiptStatus unknown : new ReceiptStatus[]{UNAVAILABLE, ABSENT, APPLIED}) {
            var p = player(); var wallet = new Book(); wallet.stake = unknown; wallet.terminal = UNAVAILABLE;
            check(GamblingPending.recover(p, wallet, e -> { throw new AssertionError(); }) == (unknown == ABSENT));
            check(p.contains("pending") == (unknown != ABSENT) && wallet.writes == 0);
        }
        var p = player(); var wallet = new Book(); wallet.writable = false;
        check(!GamblingPending.recover(p, wallet, e -> { throw new AssertionError(); }) && p.contains("pending"));
        wallet.writable = true;
        var checkpoint = p.copy();
        check(GamblingPending.recover(p, wallet, e -> { throw new AssertionError(); }) && wallet.paid == 100);
        check(GamblingPending.recover(checkpoint, wallet, e -> { throw new AssertionError(); }) && wallet.writes == 1);

        for (int game : new int[]{CRASH, MINES}) {
            var state = player(); var book = new Book(); book.stake = UNAVAILABLE;
            var expected = new Result(ROUND, game, 100, 235, 2, 235, 12345, 271);
            GamblingPending.remember(state.getCompoundOrEmpty("pending"), expected);
            check(!GamblingPending.recover(state, book, e -> { throw new AssertionError(); }));
            var reloaded = state.copy(); var records = new AtomicInteger();
            book.stake = APPLIED;
            check(GamblingPending.recover(reloaded, book, result -> {
                check(expected.equals(result)); records.incrementAndGet();
            }) && book.paid == 235 && book.writes == 1 && records.get() == 1 && !reloaded.contains("pending"));
            check(GamblingPending.recover(reloaded, book, e -> { throw new AssertionError(); }) && book.writes == 1);
        }
        System.out.println("Gambling receipt recovery: unavailable, missing, existing, payout and retry verified");
    }
}

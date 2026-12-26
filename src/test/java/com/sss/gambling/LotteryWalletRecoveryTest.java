package com.sss.gambling;

import com.sss.cryptoexchange.economy.GameWallet.ReceiptStatus;
import static com.sss.cryptoexchange.economy.GameWallet.ReceiptStatus.*;
import static com.sss.gambling.LotteryWalletRecovery.Status.*;
import java.util.UUID;
import java.util.SplittableRandom;
import java.math.BigInteger;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.nbt.CompoundTag;

public final class LotteryWalletRecoveryTest {
    private static final UUID OWNER = new UUID(0, 1), ROUND = new UUID(0, 2);
    private static final BigInteger BEFORE = BigInteger.valueOf(5000);
    private static final long PRICE = 1000;
    private static final class Ledger implements LotteryWalletRecovery.Ledger {
        ReceiptStatus stake = APPLIED, terminal = ABSENT;
        boolean writable = true;
        int debits, payouts;
        long settled = -1;
        public ReceiptStatus status(UUID id, String phase) {
            check(ROUND.equals(id), "same receipt identity");
            return phase.equals("stake") ? stake : terminal;
        }
        public boolean change(UUID id, String phase, long debit, long credit) {
            check(ROUND.equals(id), "same round");
            if (!writable) return false;
            if (phase.equals("stake")) {
                check(debit == PRICE && credit == 0, "exact stake");
                if (stake == APPLIED) return true;
                if (stake != ABSENT) return false;
                stake = APPLIED; debits++; return true;
            }
            check(debit == 0, "no second debit");
            if (terminal == APPLIED) return settled == credit;
            if (terminal != ABSENT) return false;
            terminal = APPLIED; settled = credit; payouts++; return true;
        }
    }

    public static void main(String[] args) {
        GamblingStatisticRepairTest.verify();
        var lottery = new CompoundTag();
        var ticket = LotteryState.newTicket(OWNER, ROUND, LotteryRules.Type.TREASURE, PRICE, new SplittableRandom(21));
        LotteryState.prepare(lottery, ticket, BEFORE, false);
        var unpaidBackup = lottery.copy();
        var ledger = new Ledger();
        ledger.stake = ABSENT;
        check(LotteryWalletRecovery.recover(unpaidBackup,OWNER,ledger,true,LotteryWalletRecoveryTest::unexpected) == COMPLETE
                && ledger.debits == 0 && !unpaidBackup.contains("operation"), "discard unpaid saved bet rather than charge on startup");
        check(LotteryWalletRecovery.recover(lottery,OWNER,ledger,false,LotteryWalletRecoveryTest::unexpected) == COMPLETE
                && ledger.debits == 1, "live purchase succeeds");
        var active = LotteryState.active(lottery);
        ledger.stake = UNAVAILABLE;
        check(LotteryWalletRecovery.recover(lottery,OWNER,ledger,true,LotteryWalletRecoveryTest::unexpected) == RETRY
                && com.sss.cryptoeconomy.PortNbt.hasUuid(LotteryState.active(lottery),"id"), "ordinary saved ticket also retries unreadable receipt");
        for (int i = 0; i < 5; i++)
            check(LotteryState.scratch(active, i, LotteryScratch.full(false)), "actual ticket scratch");
        check(LotteryState.finish(active, 1234), "actual ticket result");
        LotteryState.prepare(lottery, active, BEFORE.subtract(BigInteger.valueOf(PRICE)), true);
        var checkpoint = lottery.copy();
        var records = new AtomicInteger();
        check(LotteryWalletRecovery.recover(lottery,OWNER,ledger,true,LotteryWalletRecoveryTest::unexpected) == RETRY
                && lottery.contains("operation"), "saved terminal operation waits for readable stake receipt");
        ledger.stake=APPLIED; ledger.writable=false;
        check(LotteryWalletRecovery.recover(lottery,OWNER,ledger,true,LotteryWalletRecoveryTest::unexpected) == RETRY
                && ledger.payouts==0, "temporarily unwritable durable terminal retries");
        ledger.writable=true;
        check(LotteryWalletRecovery.recover(lottery,OWNER,ledger,true,t -> records.incrementAndGet()) == COMPLETE
                && ledger.payouts==1 && ledger.settled==active.getLongOr("payout", 0L) && records.get()==1
                && !lottery.contains("operation"), "recovery settles exact payout once");
        check(LotteryWalletRecovery.recover(checkpoint,OWNER,ledger,true,t -> {}) == COMPLETE
                && ledger.payouts==1 && ledger.debits==1, "restart at earlier checkpoint is ledger-idempotent");
        var invalid = checkpoint.copy();
        invalid.getCompoundOrEmpty("history").putString("unrelated", "untouched");
        invalid.put("operation", new CompoundTag());
        check(LotteryWalletRecovery.recover(invalid,OWNER,ledger,true,LotteryWalletRecoveryTest::unexpected) == REJECTED
                && invalid.contains("operation"), "malformed data retained but not spun in retry loop");
        System.out.println("Lottery wallet: saved active and terminal retry, unpaid abandon, exact recovery and one debit/credit.");
    }

    private static void unexpected(CompoundTag ignored) { throw new AssertionError("unexpected record"); }
    private static void check(boolean yes, String message) { if (!yes) throw new AssertionError(message); }
}

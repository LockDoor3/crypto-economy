package com.sss.gambling;

import com.sss.cryptoexchange.economy.GameWallet.ReceiptStatus;
import java.math.BigInteger;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;

/** Reconcile a lottery checkpoint with the durable virtual wallet, never re-debiting an unpaid saved ticket. */
final class LotteryWalletRecovery {
    enum Status { COMPLETE, RETRY, REJECTED }
    interface Ledger {
        ReceiptStatus status(UUID round, String phase);
        boolean change(UUID round, String phase, long debit, long credit);
    }

    private LotteryWalletRecovery() {}

    static Status recover(CompoundTag lottery, UUID owner, Ledger wallet, boolean saved, Consumer<CompoundTag> record) {
        if (!lottery.contains("operation")) {
            var active = LotteryState.active(lottery);
            if (active.hasUUID("id")) {
                ReceiptStatus stake = wallet.status(active.getUUID("id"), "stake");
                if (stake == ReceiptStatus.UNAVAILABLE) return Status.RETRY;
                if (stake == ReceiptStatus.ABSENT) {
                    if (active.getBoolean("journalStake")) return Status.RETRY;
                    lottery.remove("active");
                }
            }
            return Status.COMPLETE;
        }
        var operation = lottery.getCompound("operation");
        var ticket = operation.getCompound("ticket");
        if (!ticket.hasUUID("id") || !LotteryState.belongs(ticket, owner, ticket.getUUID("id")))
            return Status.REJECTED;
        UUID id = ticket.getUUID("id");
        boolean settle = operation.getBoolean("settle");
        long debit = settle ? 0 : ticket.getLong("price"), credit = settle ? ticket.getLong("payout") : 0;
        BigInteger before, after;
        try {
            before = new BigInteger(operation.getString("before"));
            after = new BigInteger(operation.getString("after"));
        } catch (NumberFormatException malformed) { return Status.REJECTED; }
        if (debit < 0 || credit < 0 || before.signum() < 0 || after.signum() < 0
                || !after.equals(before.subtract(BigInteger.valueOf(debit)).add(BigInteger.valueOf(credit))))
            return Status.REJECTED;
        if (settle || saved) {
            ReceiptStatus stake = wallet.status(id, "stake");
            if (stake == ReceiptStatus.UNAVAILABLE) return Status.RETRY;
            if (stake == ReceiptStatus.ABSENT) {
                if (settle && ticket.getBoolean("journalStake")) return Status.RETRY;
                lottery.remove("operation");
                if (settle) {
                    lottery.remove("active");
                    return Status.REJECTED;
                }
                return Status.COMPLETE;
            }
        }
        if (!wallet.change(id, settle ? "terminal" : "stake", debit, credit)) {
            var receipt = wallet.status(id, settle ? "terminal" : "stake");
            if (!settle && receipt == ReceiptStatus.ABSENT) {
                lottery.remove("operation");
                return Status.REJECTED;
            }
            // An unapplied settlement or temporarily unreadable receipt is still recoverable.
            return receipt == ReceiptStatus.APPLIED ? Status.REJECTED : Status.RETRY;
        }
        return LotteryState.recover(lottery, owner, new LotteryState.Account() {
            @Override public BigInteger balance() { return after; }
            @Override public void setBalance(BigInteger ignored) {}
            @Override public void record(CompoundTag result) { record.accept(result); }
        }) ? Status.COMPLETE : Status.REJECTED;
    }
}

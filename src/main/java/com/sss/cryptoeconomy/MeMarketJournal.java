package com.sss.cryptoeconomy;

import com.sss.cryptoexchange.economy.MeMarketWallet;
import java.util.ArrayList;
import java.util.List;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/** Snapshots are prefix lengths; nested rollback releases exactly its own reservations. */
final class MeMarketJournal extends SnapshotJournal<Integer> {
    record Reserved(MeMarketWallet.Hold hold, Runnable release, Runnable capture) {}
    private final List<Reserved> held = new ArrayList<>();

    void prepare(TransactionContext transaction) { updateSnapshots(transaction); }
    void add(Reserved reservation) { held.add(reservation); }

    @Override protected Integer createSnapshot() { return held.size(); }

    @Override protected void revertToSnapshot(Integer size) {
        while (held.size() > size) held.remove(held.size() - 1).release().run();
    }

    @Override protected void onRootCommit(Integer original) {
        // Detach before callbacks: notifications may themselves open a transaction.
        var committed = List.copyOf(held.subList(original, held.size()));
        held.subList(original, held.size()).clear();
        for (var reservation : committed) reservation.capture().run();
    }
}

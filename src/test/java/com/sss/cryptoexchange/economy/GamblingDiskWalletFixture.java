package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.UUID;

/** Real wallet journal, in a disposable directory; same receipt namespace as GamblingServer. */
public final class GamblingDiskWalletFixture implements AutoCloseable {
    private final Path file;
    private UsdtLedger ledger;
    private final UUID owner;
    public GamblingDiskWalletFixture(Path file, UUID owner) throws Exception {
        this.file = file; this.owner = owner; ledger = new UsdtLedger(file);
    }
    private UUID receipt(UUID round,String phase) {
        UUID operation = UUID.nameUUIDFromBytes(("crypto-economy:gambling:v1:" + owner + ":" + round + ":" + phase)
                .getBytes(StandardCharsets.UTF_8));
        return GameWallet.receipt(owner,operation);
    }
    public void fund(long cents) throws Exception {
        ledger.apply(UUID.randomUUID(), UsdtLedger.Operation.GIVE, owner, null, BigDecimal.valueOf(cents,2));
    }
    public long balance() { return ledger.freeUsdt(owner).movePointRight(2).longValueExact(); }
    public GameWallet.ReceiptStatus status(UUID id, String phase) {
        return ledger.hasGameWalletChange(receipt(id,phase),owner) ? GameWallet.ReceiptStatus.APPLIED : GameWallet.ReceiptStatus.ABSENT;
    }
    public boolean change(UUID id,String phase,long debit,long credit){
        try {
            ledger.gameWallet(receipt(id,phase),owner,BigDecimal.valueOf(debit,2),BigDecimal.valueOf(credit,2));
            return true;
        } catch (java.io.IOException | RuntimeException rejected) { return false; }
    }
    public void restart() throws Exception { ledger.close(); ledger=new UsdtLedger(file); }
    public void close() throws Exception {ledger.close();}
}

package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.util.UUID;

/** Exact shared-wallet purchase/hold checks without Minecraft, AE2 or network. */
public final class MeMarketWalletLedgerTest {
    private static int checked;
    private static final UUID OWNER = UUID.fromString("74274ead-3572-4e84-b394-c20f728b4cd0");
    private static final UUID OTHER = UUID.fromString("f7c74d48-6d12-4ca3-a35d-13a3d92bf100");

    private static void check(boolean condition, String reason) {
        checked++;
        if (!condition) throw new AssertionError(reason);
    }
    private static void amount(BigDecimal value, String expected) {
        check(value.compareTo(new BigDecimal(expected)) == 0, "Expected " + expected + ", got " + value);
    }
    private static BigInteger cents(long n) { return BigInteger.valueOf(n); }
    private static UUID id() { return UUID.randomUUID(); }
    @FunctionalInterface interface Operation { void run() throws Exception; }
    private static void reject(Operation operation) throws Exception {
        try { operation.run(); }
        catch (IllegalArgumentException expected) { checked++; return; }
        throw new AssertionError("Overspend or illegal wallet mutation was accepted");
    }

    private static void prices() {
        for (int cost = 1; cost <= 37; cost++) for (int bundle = 1; bundle <= 8; bundle++) {
            var price = MeMarketWallet.Price.of(cents(cost), bundle);
            for (int money = 0; money <= 30; money++) for (int request = 0; request <= 17; request++) {
                long expected = cost % bundle == 0 ? Math.min(request, money / (cost / bundle))
                        : Math.min(request / bundle, money / cost) * bundle;
                long offered = price.affordable(cents(money), request);
                check(offered == expected, "Exact non-rounded priced bundle");
                if (offered > 0) check(price.cost(offered).compareTo(cents(money)) <= 0, "No overspend");
            }
        }
        var penny = MeMarketWallet.Price.of(BigInteger.ONE, 1);
        check(penny.affordable(BigInteger.TEN.pow(28), Long.MAX_VALUE) == Long.MAX_VALUE, "Long view saturates");
        check(penny.affordable(BigInteger.TEN.pow(28), Integer.MAX_VALUE) == Integer.MAX_VALUE, "int extraction saturates");
        var fractional = MeMarketWallet.Price.of(cents(5), 3);
        check(fractional.affordable(cents(100), 2) == 0 && fractional.affordable(cents(100), 4) == 3, "Whole author-priced package");
    }

    public static void main(String[] args) throws Exception {
        prices();
        var dir = Files.createTempDirectory("me-market-ledger-regression");
        var path = dir.resolve("wallet.journal");
        var unit = MeMarketWallet.Price.of(cents(100), 1);
        try {
            try (var ledger = new UsdtLedger(path)) {
                ledger.apply(id(), UsdtLedger.Operation.GIVE, OWNER, null, new BigDecimal("10.00"));
                ledger.apply(id(), UsdtLedger.Operation.GIVE, OTHER, null, new BigDecimal("7.00"));
                var before = ledger.meBudget(OWNER);
                check(before.cents().equals(cents(1000)), "Initial ME budget");
                var hold = ledger.meReserve(OWNER, unit, 4, "minecraft:stone minecraft:overworld 0,64,0");
                check(hold != null && hold.count() == 4 && hold.cents().equals(cents(400)), "Durable reserve exact quantity");
                amount(ledger.freeUsdt(OWNER), "6");
                amount(ledger.balance(OWNER).available(), "10");
                amount(ledger.freeUsdt(OTHER), "7");
                check(ledger.meBudget(OWNER).revision() != before.revision(), "Reserve invalidates wallet view");
                check(ledger.meRecovery().isEmpty(), "Admin cannot release a live hold");
                check(!ledger.meRecover(hold.id(), false), "Owner UUID isn't a live-reserve override");
                reject(() -> ledger.apply(id(), UsdtLedger.Operation.SET, OWNER, null, new BigDecimal("3")));
                reject(() -> ledger.apply(id(), UsdtLedger.Operation.TAKE, OWNER, null, new BigDecimal("7")));
                reject(() -> ledger.gameWallet(id(), OWNER, new BigDecimal("7"), BigDecimal.ZERO));
                check(ledger.shopDebitOnce(OWNER, id(), ShopWallet.ReceiptKind.PURCHASE, new BigDecimal("7"))
                        == ShopWallet.MarketDebit.REJECTED, "Shop honors shared reserve");
                var direct = ledger.meDirectPurchase(OWNER, unit, 20);
                check(direct != null && direct.count() == 6, "Competing direct storage consumes only unreserved balance");
                amount(ledger.freeUsdt(OWNER), "0");
                amount(ledger.balance(OWNER).available(), "4");
                check(ledger.meDirectPurchase(OWNER, unit, 1) == null, "No free item");
                check(ledger.meFinish(hold, true), "Commit previously reserved expense");
                check(ledger.meFinish(hold, true), "Exact repeated capture is idempotent");
                check(!ledger.meFinish(hold, false), "A committed purchase cannot be refunded by late abort");
                amount(ledger.freeUsdt(OWNER), "0");
                amount(ledger.balance(OWNER).available(), "0");
                amount(ledger.freeUsdt(OTHER), "7");

                // One owner gets an EMC preparation AFTER a valid ME hold. The original
                // shared-balance validation must remain safe in either order of settlement.
                ledger.apply(id(), UsdtLedger.Operation.GIVE, OWNER, null, new BigDecimal("10"));
                var next = ledger.meReserve(OWNER, unit, 4, "minecraft:stone");
                check(next != null, "Second durable reserve");
                long priorRevision = ledger.meBudget(OWNER).revision();
                var emc = ledger.prepareExchange(id(), OWNER, false, new BigDecimal("6"));
                check(ledger.meBudget(OWNER).cents().signum() == 0, "Prepared exchange hides unavailable catalogue");
                check(ledger.meBudget(OWNER).revision() != priorRevision, "EMC preparation invalidates view");
                check(ledger.meReserve(OWNER, unit, 1, "minecraft:stone") == null, "EMC recovery prevents new ME reserve");
                check(ledger.meDirectPurchase(OWNER, unit, 1) == null, "EMC recovery prevents direct purchase");
                check(ledger.meFinish(next, true), "Capture a previously authorized hold while EMC is prepared");
                ledger.finishExchange(emc, true);
                amount(ledger.freeUsdt(OWNER), "0");
                ledger.apply(id(), UsdtLedger.Operation.GIVE, OWNER, null, new BigDecimal("2"));
                var abort = ledger.meReserve(OWNER, unit, 1, "minecraft:stone");
                check(abort != null && ledger.meFinish(abort, false), "Ordinary abort releases exactly one hold");
                amount(ledger.freeUsdt(OWNER), "2");
            }
            try (var reopened = new UsdtLedger(path)) {
                amount(reopened.freeUsdt(OWNER), "2");
                amount(reopened.balance(OWNER).available(), "2");
                amount(reopened.freeUsdt(OTHER), "7");
                check(reopened.meRecovery().isEmpty(), "All normally resolved reservations replay");
            }
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(dir);
        }
        System.out.println("MeMarketWalletLedgerTest passed: " + checked + " checks");
    }
}

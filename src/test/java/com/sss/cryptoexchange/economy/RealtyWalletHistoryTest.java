package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static com.sss.cryptoexchange.economy.UsdtLedger.Operation.*;

public final class RealtyWalletHistoryTest {
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("realty-wallet-");
        Path journal = directory.resolve("wallet.journal");
        UUID player = UUID.randomUUID(), debit = id("fresh-debit"), refund = id("fresh-refund");
        try (var ledger = new UsdtLedger(journal)) {
            ledger.apply(UUID.randomUUID(), GIVE, player, null, amount(100_000));
            ledger.realtyWallet(debit, player, true, amount(50_000));
            ledger.realtyWallet(debit, player, true, amount(50_000));
            check(ledger.hasGameWalletChange(debit, player), "typed debit recognized by old order recovery API");
            ledger.realtyWallet(refund, player, false, amount(40_000));
            ledger.realtyWallet(refund, player, false, amount(40_000));
            check(ledger.hasGameWalletChange(refund, player), "typed refund recognized by old order recovery API");
            expectInvalid(() -> ledger.realtyWallet(refund, player, false, amount(39_999)));
            expectInvalid(() -> ledger.realtyWallet(refund, player, true, amount(40_000)));
            expectInvalid(() -> ledger.realtyWallet(refund, UUID.randomUUID(), false, amount(40_000)));
            verifyRows(ledger, player, debit, refund);
        }
        long size = Files.size(journal);
        try (var ledger = new UsdtLedger(journal)) {
            ledger.realtyWallet(debit, player, true, amount(50_000));
            ledger.realtyWallet(refund, player, false, amount(40_000));
            verifyRows(ledger, player, debit, refund);
        }
        check(Files.size(journal) == size, "same receipts are never appended again");
        String raw = new String(Files.readAllBytes(journal), StandardCharsets.ISO_8859_1);
        check(!raw.contains("REALTY_PURCHASE") && !raw.contains("REALTY_REFUND"), "rollback-compatible wallet encoding");
        check(raw.contains("\tGAME_WALLET\t" + player + "\t\t0050000.00000000\t0.00000000"), "raw debit preserves original amount");
        check(raw.contains("\tGAME_WALLET\t" + player + "\t\t000.00000000\t40000.00000000"), "raw refund preserves original amount");

        Path legacy = directory.resolve("legacy.journal");
        try (var ledger = new UsdtLedger(legacy)) {
            ledger.apply(UUID.randomUUID(), GIVE, player, null, amount(100_000));
            ledger.gameWallet(debit, player, amount(50_000), BigDecimal.ZERO);
            ledger.gameWallet(refund, player, BigDecimal.ZERO, amount(40_000));
            check(ledger.displayHistory(player, "REALTY", 0).isEmpty(), "old game records start invisible");
            expectInvalid(() -> ledger.realtyWallet(debit, player, true, amount(49_999)));
            expectInvalid(() -> ledger.realtyWallet(refund, player, true, amount(40_000)));
            check(ledger.displayHistory(player, "REALTY", 0).isEmpty(), "wrong receipt cannot be classified");
            ledger.realtyWallet(debit, player, true, amount(50_000));
            ledger.realtyWallet(refund, player, false, amount(40_000));
            verifyRows(ledger, player, debit, refund);
        }
        long legacySize = Files.size(legacy);
        try (var ledger = new UsdtLedger(legacy)) {
            ledger.realtyWallet(debit, player, true, amount(50_000));
            ledger.realtyWallet(refund, player, false, amount(40_000));
            verifyRows(ledger, player, debit, refund);
        }
        check(Files.size(legacy) == legacySize, "legacy classification does not duplicate or debit across restart");
        verifyAccess(directory);
        verifyOrderFee(directory);
        System.out.println("Realty wallet purchase/refund history one-time access and order fee hold checks passed.");
    }

    private static void verifyOrderFee(Path directory) throws Exception {
        Path journal = directory.resolve("realty-order-fee.journal");
        UUID owner = UUID.randomUUID(), stranger = UUID.randomUUID();
        UUID cancelOrder = UUID.randomUUID(), placeOrder = UUID.randomUUID(), noFeeOrder = UUID.randomUUID();
        UUID cancelBase = id("fee-cancel-base"), placeBase = id("fee-place-base"), clearBase = id("fee-clear-base");
        var base = amount(50);
        var fee = amount(100);
        try (var ledger = new UsdtLedger(journal)) {
            ledger.apply(UUID.randomUUID(), GIVE, owner, null, new BigDecimal("149.99"));
            long before = Files.size(journal);
            expectInvalid(() -> ledger.fundRealtyOrder(cancelBase, owner, cancelOrder, base));
            check(ledger.realtyOrderFeeState(owner, cancelOrder) == RealtyWallet.FeeState.ABSENT
                    && ledger.displayHistory(owner, "REALTY", 0).isEmpty()
                    && ledger.balance(owner).available().compareTo(new BigDecimal("149.99")) == 0
                    && Files.size(journal) == before, "one cent short leaves neither purchase nor hold");
            ledger.apply(UUID.randomUUID(), GIVE, owner, null, new BigDecimal("0.01"));
            ledger.fundRealtyOrder(cancelBase, owner, cancelOrder, base);
            long funded = Files.size(journal);
            ledger.fundRealtyOrder(cancelBase, owner, cancelOrder, base);
            ledger.realtyWallet(cancelBase, owner, true, base);
            expectInvalid(() -> ledger.fundRealtyOrder(cancelBase, owner, cancelOrder, amount(51)));
            expectInvalid(() -> ledger.fundRealtyOrder(id("other-base"), owner, cancelOrder, base));
            expectInvalid(() -> ledger.settleRealtyOrderFee(stranger, cancelOrder, true));
            expectInvalid(() -> ledger.apply(UUID.randomUUID(), TAKE, owner, null, new BigDecimal("0.01")));
            expectInvalid(() -> ledger.apply(UUID.randomUUID(), SET, owner, null, new BigDecimal("99.99")));
            expectInvalid(() -> ledger.gameWallet(id("blocked-spend"), owner, new BigDecimal("0.01"), BigDecimal.ZERO));
            check(ledger.realtyOrderFeeState(owner, cancelOrder) == RealtyWallet.FeeState.HELD
                    && ledger.realtyOrderFeeState(stranger, cancelOrder) == RealtyWallet.FeeState.ABSENT
                    && ledger.hasGameWalletChange(cancelBase, owner) && !ledger.hasGameWalletDebit(cancelBase, owner)
                    && ledger.balance(owner).available().compareTo(fee) == 0
                    && ledger.freeUsdt(owner).signum() == 0 && Files.size(journal) == funded,
                    "fee only restricts spending; legacy base receipt query still works; exact retry never appends");
            var rows = ledger.displayHistory(owner, "REALTY", 0);
            check(ledger.shopTotals(owner).get(3).realtySpent().compareTo(base)==0,"fee hold is not spending");
            check(rows.size() == 1 && rows.get(0).entry().id().equals(cancelBase)
                    && rows.get(0).entry().amount().compareTo(base) == 0,
                    "only base cost appears before first placement");
        }
        try (var ledger = new UsdtLedger(journal)) {
            check(ledger.realtyOrderFeeState(owner, cancelOrder) == RealtyWallet.FeeState.HELD
                    && ledger.freeUsdt(owner).signum() == 0, "active hold survives restart");
            ledger.settleRealtyOrderFee(owner, cancelOrder, false);
            long released = Files.size(journal);
            ledger.settleRealtyOrderFee(owner, cancelOrder, false);
            expectInvalid(() -> ledger.settleRealtyOrderFee(owner, cancelOrder, true));
            check(ledger.realtyOrderFeeState(owner, cancelOrder) == RealtyWallet.FeeState.RELEASED
                    && ledger.balance(owner).available().compareTo(fee) == 0
                    && ledger.freeUsdt(owner).compareTo(fee) == 0
                    && ledger.displayHistory(owner, "REALTY", 0).size() == 1 && Files.size(journal) == released,
                    "release returns spendability, not money or a fictitious refund");
            // Clear-only orders continue using the existing fee-free purchase.
            ledger.realtyWallet(clearBase, owner, true, base);
            check(ledger.realtyOrderFeeState(owner, noFeeOrder) == RealtyWallet.FeeState.ABSENT
                    && ledger.freeUsdt(owner).compareTo(base) == 0, "ordinary clear-only debit has no fee hold");
            ledger.apply(UUID.randomUUID(), GIVE, owner, null, fee);
            ledger.fundRealtyOrder(placeBase, owner, placeOrder, base);
            ledger.settleRealtyOrderFee(owner, placeOrder, true);
            long captured = Files.size(journal);
            ledger.fundRealtyOrder(placeBase, owner, placeOrder, base);
            ledger.settleRealtyOrderFee(owner, placeOrder, true);
            expectInvalid(() -> ledger.settleRealtyOrderFee(owner, placeOrder, false));
            check(ledger.freeUsdt(owner).signum() == 0 && ledger.balance(owner).available().signum() == 0
                    && ledger.realtyOrderFeeState(owner, placeOrder) == RealtyWallet.FeeState.CAPTURED
                    && Files.size(journal) == captured, "capture debits the held amount once");
        }
        try (var ledger = new UsdtLedger(journal)) {
            long captured = Files.size(journal);
            ledger.settleRealtyOrderFee(owner, cancelOrder, false);
            ledger.settleRealtyOrderFee(owner, placeOrder, true);
            check(ledger.realtyOrderFeeState(owner, cancelOrder) == RealtyWallet.FeeState.RELEASED
                    && ledger.realtyOrderFeeState(owner, placeOrder) == RealtyWallet.FeeState.CAPTURED
                    && ledger.balance(owner).available().signum() == 0 && Files.size(journal) == captured,
                    "settled states and balances replay without an extra write");
            check(ledger.shopTotals(owner).get(3).realtySpent().compareTo(base.multiply(amount(3)).add(fee))==0,
                    "three bases and one captured fee after release, retry, and replay");
            var feeReceipt = RealtyWallet.orderFeeHistoryId(owner, placeOrder);
            var rows = ledger.displayHistory(owner, "REALTY", 0);
            check(rows.size() == 4 && rows.stream().filter(row -> row.entry().id().equals(feeReceipt)
                    && row.entry().operation() == REALTY_PURCHASE && row.entry().amount().compareTo(fee) == 0).count() == 1,
                    "only a captured fee produces one typed Realty purchase");
            var labels = java.util.Map.of(feeReceipt,
                    new RealtyWallet.HistoryBuilding(owner, true, RealtyWallet.ORDER_FEE_CENTS, "Windmill"));
            check(rows.stream().filter(row -> "Windmill".equals(
                    RealtyWallet.historyBuildingName(owner, row.entry(), labels))).count() == 1,
                    "fee receipt can be labeled with the matching building");
        }
    }

    private static void verifyAccess(Path directory) throws Exception {
        UUID owner = UUID.randomUUID(), other = UUID.randomUUID();
        Path journal = directory.resolve("access-world.journal");
        var fee = amount(5000);
        long oldPrice = com.sss.cryptoeconomy.RealtyAccessSettings.DEFAULT_PRICE_CENTS;
        long newPrice = 650_075L;
        var paidAccess = new RealtyAccess.Fee(true, oldPrice);
        var repricedAccess = new RealtyAccess.Fee(true, newPrice);
        var freeAccess = new RealtyAccess.Fee(false, oldPrice);
        check(!RealtyAccess.status(null).available() && "unavailable".equals(RealtyAccess.confirm(null, oldPrice).code()),
                "no access or payment without a supported player");
        check(oldPrice == 500_000L, "whole-cent access fee");
        check(!RealtyAccess.receipt(owner).equals(RealtyAccess.receipt(other)), "access receipt is owner-scoped");
        try (var ledger = new UsdtLedger(journal)) {
            var low = new BigDecimal("4999.99");
            ledger.apply(UUID.randomUUID(), GIVE, owner, null, low);
            long start = Files.size(journal);
            var view = RealtyAccess.status(ledger, owner, paidAccess);
            check(view.available() && !view.unlocked() && view.balanceCents().longValueExact() == 499_999L
                    && view.priceCents() == oldPrice, "authoritative cent balance and price before approval");
            var insufficient = RealtyAccess.confirm(ledger, owner, oldPrice, () -> paidAccess);
            check("insufficient_funds".equals(insufficient.code()) && !insufficient.status().unlocked(),
                    "one cent short offers no entitlement");
            check(Files.size(journal) == start && ledger.balance(owner).available().compareTo(low) == 0,
                    "failed access did not append or debit");
            check(RealtyAccess.status(ledger, owner, freeAccess).unlocked(), "free setting permits app navigation");
            check("already_unlocked".equals(RealtyAccess.confirm(ledger, owner, oldPrice, () -> freeAccess).code()),
                    "stale confirmation while fee disabled is not a debit");
            var probes = new java.util.concurrent.atomic.AtomicInteger();
            check("already_unlocked".equals(RealtyAccess.confirm(ledger, owner, oldPrice,
                    () -> probes.getAndIncrement() == 0 ? paidAccess : freeAccess).code()),
                    "setting is checked again inside confirmation");
            var stale = RealtyAccess.confirm(ledger, owner, oldPrice, () -> repricedAccess);
            check("price_changed".equals(stale.code()) && stale.status().priceCents() == newPrice,
                    "stale confirmation returns the replacement quote");
            probes.set(0);
            var queued = RealtyAccess.confirm(ledger, owner, oldPrice,
                    () -> probes.getAndIncrement() == 0 ? paidAccess : repricedAccess);
            check("price_changed".equals(queued.code()), "a reprice during confirmation also requires approval");
            check(!RealtyAccess.status(ledger, owner, paidAccess).unlocked() && Files.size(journal) == start,
                    "free opening and stale quotes did not establish a receipt");
            ledger.apply(UUID.randomUUID(), GIVE, owner, null, new BigDecimal("0.01"));
            var paid = RealtyAccess.confirm(ledger, owner, oldPrice, () -> paidAccess);
            check("unlocked".equals(paid.code()) && paid.status().unlocked() && paid.status().balanceCents().signum() == 0,
                    "explicit exact-balance confirmation pays exactly 5000");
            long paidSize = Files.size(journal);
            check("already_unlocked".equals(RealtyAccess.confirm(ledger, owner, newPrice, () -> repricedAccess).code())
                    && Files.size(journal) == paidSize, "same player cannot pay twice even after a reprice");
            check(!RealtyAccess.status(ledger, other, paidAccess).unlocked(), "another account is not entitled");
            check(ledger.displayHistory(owner, "REALTY", 0).isEmpty(), "access is not a construction purchase");
            var newFee = new BigDecimal("6500.75");
            ledger.apply(UUID.randomUUID(), GIVE, other, null, newFee);
            var newlyPaid = RealtyAccess.confirm(ledger, other, newPrice, () -> repricedAccess);
            check(newlyPaid.status().unlocked() && newlyPaid.status().balanceCents().signum() == 0,
                    "new access is purchased for the configured amount, including fractional USDT");
        }
        try (var ledger = new UsdtLedger(journal)) {
            long start = Files.size(journal);
            check(RealtyAccess.status(ledger, owner, paidAccess).unlocked(), "paid receipt survives restart");
            check(RealtyAccess.status(ledger, owner, freeAccess).unlocked()
                    && RealtyAccess.status(ledger, owner, repricedAccess).unlocked(), "old entitlement survives toggling and repricing");
            check(RealtyAccess.status(ledger, other, paidAccess).unlocked(), "new entitlement survives restart and price restore");
            check(ledger.shopTotals(owner).get(3).realtySpent().compareTo(fee)==0
                    &&ledger.shopTotals(other).get(3).realtySpent().compareTo(new BigDecimal("6500.75"))==0,
                    "owner-specific access cost exactly as charged");
            check("already_unlocked".equals(RealtyAccess.confirm(ledger, owner, newPrice, () -> repricedAccess).code())
                    && Files.size(journal) == start, "no debit again after opening save");
        }
        try (var ledger = new UsdtLedger(directory.resolve("different-world.journal"))) {
            ledger.apply(UUID.randomUUID(), GIVE, owner, null, fee.multiply(BigDecimal.TEN));
            check(!RealtyAccess.status(ledger, owner, paidAccess).unlocked(), "the same account must unlock separately in another world");
            ledger.gameWallet(RealtyAccess.receipt(owner), owner, fee, BigDecimal.ONE);
            check(!RealtyAccess.status(ledger, owner, paidAccess).unlocked(), "same ID with a payout is not an entitlement");
            long start = Files.size(directory.resolve("different-world.journal"));
            expectInvalid(() -> RealtyAccess.confirm(ledger, owner, oldPrice, () -> paidAccess));
            check(Files.size(directory.resolve("different-world.journal")) == start, "mismatched receipt remains unchanged");
        }
    }

    private static UUID id(String text) {
        return UUID.nameUUIDFromBytes(text.getBytes(StandardCharsets.UTF_8));
    }

    private static BigDecimal amount(long dollars) { return BigDecimal.valueOf(dollars); }

    private static void verifyRows(UsdtLedger ledger, UUID player, UUID debit, UUID refund) {
        for(var period:ledger.shopTotals(player))check(period.realtySpent().compareTo(amount(50_000))==0
                &&period.spent().signum()==0,"gross real estate debit once, not the refund or a shop charge");
        check(ledger.balance(player).available().compareTo(amount(90_000)) == 0, "net cost is 10,000");
        var rows = ledger.displayHistory(player, "REALTY", 0);
        check(rows.size() == 2, "one purchase and one refund");
        check(rows.stream().anyMatch(row -> row.entry().operation() == REALTY_PURCHASE
                && row.entry().amount().compareTo(amount(50_000)) == 0), "50,000 purchase");
        check(rows.stream().anyMatch(row -> row.entry().operation() == REALTY_REFUND
                && row.entry().amount().compareTo(amount(40_000)) == 0), "40,000 partial refund");
        check(ledger.displayHistory(player, "SHOP", 0).isEmpty(), "realty does not pollute shop turnover");
        var labels = java.util.Map.of(
                debit, new RealtyWallet.HistoryBuilding(player, true, 5_000_000L, "Windmill"),
                refund, new RealtyWallet.HistoryBuilding(player, false, 4_000_000L, "Windmill"));
        for (var row : rows) {
            var entry = row.entry();
            check("Windmill".equals(RealtyWallet.historyBuildingName(player, entry, labels)),
                    "fresh or recovered typed receipt matches named order");
            check(RealtyWallet.historyBuildingName(UUID.randomUUID(), entry, labels) == null, "other owner never gets the name");
            check(RealtyWallet.historyBuildingName(player, entry, java.util.Map.of()) == null, "unmatched history has no label");
            boolean purchase = entry.operation() == REALTY_PURCHASE;
            var id = purchase ? debit : refund;
            long actual = entry.amount().movePointRight(2).longValueExact();
            var wrongAmount = new RealtyWallet.HistoryBuilding(player, purchase, actual + 1, "Other");
            var wrongKind = new RealtyWallet.HistoryBuilding(player, !purchase, actual, "Other");
            var wrongOwner = new RealtyWallet.HistoryBuilding(UUID.randomUUID(), purchase, actual, "Other");
            check(RealtyWallet.historyBuildingName(player, entry, java.util.Map.of(id, wrongAmount)) == null, "unmatched amount");
            check(RealtyWallet.historyBuildingName(player, entry, java.util.Map.of(id, wrongKind)) == null, "unmatched type");
            check(RealtyWallet.historyBuildingName(player, entry, java.util.Map.of(id, wrongOwner)) == null, "unmatched owner");
            var unrelated = new UsdtLedger.Entry(entry.id(), entry.time(), SHOP_SALE, player, null, entry.amount(), entry.details());
            check(RealtyWallet.historyBuildingName(player, unrelated, labels) == null, "name never decorates a shop entry");
        }
        var json = new com.google.gson.Gson();
        var wire = new com.sss.cryptoexchange.network.ExchangeWire.History(10L, "REALTY_PURCHASE", amount(-50_000),
                null, false, "USDT", null, null, null, null, null, "Windmill");
        String payload = json.toJson(wire);
        check("Windmill".equals(json.fromJson(payload, wire.getClass()).buildingName()), "optional name survives reply JSON");
        check(json.fromJson(payload.replace(",\"buildingName\":\"Windmill\"", ""), wire.getClass()).buildingName() == null,
                "old reply JSON without name remains compatible");

    }

    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }

    private static void expectInvalid(Checked action) throws Exception {
        try {
            action.run();
            throw new AssertionError("Mismatched wallet operation accepted");
        } catch (IllegalArgumentException expected) { }
    }

    @FunctionalInterface
    private interface Checked { void run() throws Exception; }
}

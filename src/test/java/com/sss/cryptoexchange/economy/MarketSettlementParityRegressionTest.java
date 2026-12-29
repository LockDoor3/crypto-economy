package com.sss.cryptoexchange.economy;

import com.sss.cryptoeconomy.achievement.AchievementRules;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * Cross-port regression for the virtual catalog and its wallet-derived achievement inputs.
 * Reopening the ledger exercises the persisted recovery boundary; process termination itself
 * is covered by MeMarketCrashRecoveryTest. All files belong to this temporary fixture.
 */
public final class MarketSettlementParityRegressionTest {
    private static final UUID OWNER = new UUID(0, 1);
    private static final UUID NEIGHBOR = new UUID(0, 2);
    private static final BigInteger ZERO = BigInteger.ZERO;
    private static final MeMarketWallet.Price STONE = MeMarketWallet.Price.of(BigInteger.ONE, 1);
    private static final MeMarketWallet.Price BUNDLE = MeMarketWallet.Price.of(BigInteger.valueOf(5), 3);
    private static final BigDecimal NEIGHBOR_MONEY = new BigDecimal("0.64999999");
    private static int checks;

    private static void verify(boolean condition, String reason) {
        ++checks;
        if (!condition) throw new AssertionError(reason);
    }

    private static long purchaseRows(UsdtLedger ledger, UUID owner) {
        return ledger.history(owner, 0, 64).stream()
                .filter(row -> row.operation() == UsdtLedger.Operation.SHOP_PURCHASE).count();
    }

    private static int inspect(UsdtLedger ledger, UUID owner, BigDecimal balance, int pending, int receipts,
                               int earned) {
        BigInteger cents = balance.movePointRight(2).toBigInteger();
        BigDecimal free = balance.subtract(BigDecimal.valueOf(pending, 2));
        verify(ledger.balance(owner).available().compareTo(balance) == 0, "gross balance: " + owner);
        verify(ledger.freeUsdt(owner).compareTo(free) == 0, "free balance including sub-cent dust: " + owner);
        verify(ledger.meBudget(owner).cents().equals(cents.subtract(BigInteger.valueOf(pending))),
                "catalog must expose only whole spendable cents: " + owner);
        verify(purchaseRows(ledger, owner) == receipts, "a completed receipt must be counted exactly once");

        var stats = AchievementEconomyStats.snapshot(ledger, owner, asset -> null, asset -> null);
        verify(stats.wealth().equals(cents), "unsettled holds must not count as spending");
        verify(stats.trades() == 0 && stats.realized().signum() == 0 && stats.cryptoValue().signum() == 0
                && stats.payouts() == 0 && stats.miningUsdt().signum() == 0 && !stats.wholeCoin(),
                "ME wallet activity must not award exchange or mining progress");
        var rules = new AchievementRules.Stats(stats.wealth(), 0, ZERO, 0, 0, 0, stats.payouts(),
                stats.miningUsdt(), stats.trades(), stats.realized(), stats.cryptoValue(), stats.wholeCoin(),
                ZERO, 0, ZERO, ZERO, ZERO);
        int next = AchievementRules.advance(earned, AchievementRules.evaluate(rules));
        verify((next & ~31) == 0, "wealth alone must never award another category");
        return next;
    }

    private static void runCase(Path file, BigDecimal opening, int expectedTierMask,
                                boolean captureFirst, boolean reverseOrder) throws Exception {
        MeMarketWallet.Hold first;
        MeMarketWallet.Hold second;
        MeMarketWallet.Hold other;
        try (var ledger = new UsdtLedger(file)) {
            ledger.apply(new UUID(0, 10), UsdtLedger.Operation.GIVE, OWNER, null, opening);
            ledger.apply(new UUID(0, 11), UsdtLedger.Operation.GIVE, NEIGHBOR, null, NEIGHBOR_MONEY);
            verify(inspect(ledger, OWNER, opening, 0, 0, 0) == expectedTierMask, "initial earned prefix");
            verify(STONE.affordable(ledger.meBudget(NEIGHBOR).cents(), 100) == 64,
                    "64 spendable cents must display 64 one-cent items");
            first = ledger.meReserve(OWNER, BUNDLE, 8, "minecraft:stone");
            second = ledger.meReserve(OWNER, STONE, 7, "minecraft:iron_ingot");
            other = ledger.meReserve(NEIGHBOR, STONE, 4, "minecraft:stone");
            verify(first != null && first.owner().equals(OWNER) && first.count() == 6
                    && first.cents().equals(BigInteger.TEN), "two whole priced bundles");
            verify(second != null && second.owner().equals(OWNER) && second.count() == 7
                    && second.cents().intValueExact() == 7, "second interface shares the same budget");
            verify(other != null && other.owner().equals(NEIGHBOR) && other.count() == 4,
                    "different interface owner uses their own catalog");
            verify(ledger.meRecovery().isEmpty(), "new reservations must not appear as unresolved");
            verify(inspect(ledger, OWNER, opening, 17, 0, 0) == expectedTierMask, "holds are not expenses");
            verify(inspect(ledger, NEIGHBOR, NEIGHBOR_MONEY, 4, 0, 0) == 0, "owner isolation");
            var bought = ledger.meDirectPurchase(NEIGHBOR, STONE, 500);
            verify(bought != null && bought.count() == 60, "remaining sixty cents, not sixty-four");
            verify(ledger.meDirectPurchase(NEIGHBOR, STONE, 1) == null, "fractional cent cannot buy an item");
        }
        var a = reverseOrder ? second : first;
        var b = reverseOrder ? first : second;
        boolean captureA = reverseOrder != captureFirst;
        BigDecimal neighborAfter = new BigDecimal("0.04999999");
        BigDecimal afterA = captureA ? opening.subtract(new BigDecimal(a.cents(), 2)) : opening;

        try (var reopened = new UsdtLedger(file)) {
            verify(reopened.meRecovery().size() == 3, "all independent holds survive a restart");
            for (var hold : new MeMarketWallet.Hold[]{first, second, other}) {
                verify(reopened.meRecovery().stream().anyMatch(r -> r.hold().equals(hold.id())
                        && r.owner().equals(hold.owner()) && r.cents().equals(hold.cents())),
                        "recovery must preserve hold, owner and exact cost");
            }
            verify(reopened.meRecover(a.id(), captureA), "first recovery decision");
            verify(!reopened.meRecover(a.id(), captureA) && !reopened.meRecover(a.id(), !captureA),
                    "repeating a recovery decision changes nothing");
            inspect(reopened, OWNER, afterA, b.cents().intValueExact(), captureA ? 1 : 0, expectedTierMask);
            inspect(reopened, NEIGHBOR, neighborAfter, 4, 1, 0);
        }
        try (var reopened = new UsdtLedger(file)) {
            verify(reopened.meRecovery().size() == 2, "previous decision must be durable on next restart");
            verify(reopened.meRecover(other.id(), false), "release neighbor hold independently");
            verify(reopened.meRecover(b.id(), !captureA), "finish remaining owner hold");
            verify(!reopened.meRecover(other.id(), true), "aborted receipt must stay aborted");
        }
        try (var reopened = new UsdtLedger(file)) {
            verify(reopened.meRecovery().isEmpty(), "all holds resolved");
            BigDecimal finalBalance = opening.subtract(new BigDecimal((captureFirst ? first : second).cents(), 2));
            verify(inspect(reopened, OWNER, finalBalance, 0, 1, expectedTierMask) == expectedTierMask,
                    "spending below a threshold must not revoke the already earned tier");
            verify(inspect(reopened, NEIGHBOR, neighborAfter, 0, 1, 0) == 0, "other owner's progress");
        }
    }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("ce-settlement-parity-");
        Path ledgerFile = dir.resolve("wallet.journal");
        BigDecimal[] starts = { new BigDecimal("2500.00000001"), new BigDecimal("90071992547409.93") };
        // At the first starting balance, a debit of only a few cents crosses the first tier.
        // The second has more than 2^53 cents, so accidental double conversion loses precision.
        int[] masks = { 1, 31 };
        try {
            for (int i = 0; i < starts.length; ++i) {
                for (boolean capture : new boolean[]{true, false}) {
                    for (boolean reverse : new boolean[]{true, false}) {
                        try {
                            runCase(ledgerFile, starts[i], masks[i], capture, reverse);
                        } finally {
                            Files.deleteIfExists(ledgerFile);
                        }
                    }
                }
            }
        } finally {
            Files.deleteIfExists(dir);
        }
        System.out.println("MarketSettlementParityRegressionTest: 8 scenarios, " + checks + " assertions");
    }
}

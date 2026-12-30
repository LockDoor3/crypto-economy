package com.sss.cryptoexchange.economy;

import com.mojang.logging.LogUtils;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.MinecraftServer;

/** All amounts are whole cents of the existing virtual USDT wallet. No detached currency. */
public final class MeMarketWallet {
    private static final org.slf4j.Logger LOG = LogUtils.getLogger();
    private static final BigInteger LONG_LIMIT = BigInteger.valueOf(Long.MAX_VALUE);
    private static final BigInteger MAX_CENTS = ExchangeRates.MAX_USDT.movePointRight(2).toBigIntegerExact();
    private MeMarketWallet() {}

    public record Price(BigInteger bundleCents, int bundleItems) {
        public Price {
            if (bundleCents == null || bundleCents.signum() <= 0 || bundleCents.compareTo(MAX_CENTS) > 0
                    || bundleItems < 1 || bundleItems > 64) throw new IllegalArgumentException("Invalid ME market quote");
        }

        /** Use exact unit prices when possible. Never round a fractional-cent bundle into an exploit. */
        public static Price of(BigInteger cents, int count) {
            var whole = cents.divideAndRemainder(BigInteger.valueOf(count));
            return whole[1].signum() == 0 ? new Price(whole[0], 1) : new Price(cents, count);
        }

        public long affordable(BigInteger cents, long requested) {
            if (cents == null || cents.signum() <= 0 || requested < bundleItems) return 0;
            var maxBundles = BigInteger.valueOf(requested / bundleItems);
            return cents.min(MAX_CENTS).divide(bundleCents).min(maxBundles)
                    .multiply(BigInteger.valueOf(bundleItems)).min(LONG_LIMIT).longValueExact();
        }

        public BigInteger cost(long count) {
            if (count < bundleItems || count % bundleItems != 0) throw new IllegalArgumentException("Incomplete priced bundle");
            return bundleCents.multiply(BigInteger.valueOf(count / bundleItems));
        }
    }

    public record Budget(long revision, BigInteger cents) {}
    public record Hold(UUID id, UUID owner, long count, BigInteger cents) {}
    public record Purchase(UUID receipt, long count) {}
    public record Recovery(UUID hold, UUID owner, BigInteger cents, String details) {}
    public record Maintenance(int nonTailReleases, int releaseLimit, int restoredHolds, boolean genericPaused) {}

    static UUID decisionId(UUID hold, boolean capture) {
        return UUID.nameUUIDFromBytes(("crypto_economy:me-market:" + (capture ? "capture:" : "release:") + hold)
                .getBytes(StandardCharsets.UTF_8));
    }

    public static UUID purchaseReceipt(Hold hold) { return decisionId(hold.id(), true); }

    static String detail(String description, long count) {
        if (description == null) description = "unknown";
        String value = description.replaceAll("[^ -~]", "?").replace('|', '/');
        if (value.length() > 200) value = value.substring(0, 200);
        return count + "|" + value;
    }

    static boolean validDetail(String detail) {
        if (detail == null || detail.length() > 222 || !detail.matches("[1-9][0-9]{0,18}\\|[ -~]{1,200}")) return false;
        try { return Long.parseLong(detail.substring(0, detail.indexOf('|'))) > 0; }
        catch (NumberFormatException invalid) { return false; }
    }

    /** Nonblocking readiness check. The authoritative mutation always uses the storage worker. */
    public static long revision(MinecraftServer server) {
        if (server == null || !server.isSameThread()) return -1;
        var world = EconomyLifecycle.get(server);
        var ledger = world == null ? null : world.ledgerIfReady();
        return ledger == null ? -1 : ledger.meWalletRevision();
    }

    public static Budget budget(MinecraftServer server, UUID owner) {
        if (server == null || owner == null || !server.isSameThread()) return new Budget(-1, BigInteger.ZERO);
        var world = EconomyLifecycle.get(server);
        var ledger = world == null ? null : world.ledgerIfReady();
        try { return ledger == null ? new Budget(-1, BigInteger.ZERO) : ledger.meBudget(owner,TeamWallet.activeShopTeam(server,owner)); }
        catch (RuntimeException unavailable) { return new Budget(-1, BigInteger.ZERO); }
    }

    public static Hold reserve(MinecraftServer server, UUID owner, Price price, long requested, String description) {
        if (server == null || owner == null || price == null || requested <= 0 || !server.isSameThread()) return null;
        var world = EconomyLifecycle.get(server);
        if (world == null || world.ledgerIfReady() == null) return null;
        try { UUID team=TeamWallet.activeShopTeam(server,owner);return world.submit(ledger -> ledger.meReserve(owner, price, requested, description,team)).join(); }
        catch (RuntimeException unavailable) { return null; }
    }

    /** A failed close leaves an irrevocable reservation for recovery; never return it speculatively. */
    public static boolean finish(MinecraftServer server, Hold hold, boolean capture) {
        if (server == null || hold == null || !server.isSameThread()) return false;
        var world = EconomyLifecycle.get(server);
        if (world == null) return false;
        try {
            if (world.submit(ledger -> ledger.meFinish(hold, capture)).join()) return true;
        } catch (RuntimeException unavailable) {
            LOG.error("ME market {} receipt {} remains unresolved for {}", capture ? "capture" : "release",
                    hold.id(), hold.owner(), unavailable);
            return false;
        }
        LOG.warn("ME market {} receipt {} remains unresolved for {}", capture ? "capture" : "release",
                hold.id(), hold.owner());
        return false;
    }

    public static Purchase purchase(MinecraftServer server, UUID owner, Price price, long requested) {
        if (server == null || owner == null || price == null || requested <= 0 || !server.isSameThread()) return null;
        var world = EconomyLifecycle.get(server);
        if (world == null || world.ledgerIfReady() == null) return null;
        try { UUID team=TeamWallet.activeShopTeam(server,owner);return world.submit(ledger -> ledger.meDirectPurchase(owner, price, requested,team)).join(); }
        catch (RuntimeException unavailable) { return null; }
    }

    public static CompletableFuture<Maintenance> maintenance(MinecraftServer server) {
        var world = EconomyLifecycle.get(server);
        return world == null ? CompletableFuture.failedFuture(new IllegalStateException("Economy unavailable"))
                : world.submit(UsdtLedger::meMaintenance);
    }

    public static CompletableFuture<List<Recovery>> pending(MinecraftServer server) {
        var world = EconomyLifecycle.get(server);
        return world == null ? CompletableFuture.failedFuture(new IllegalStateException("Economy unavailable"))
                : world.submit(UsdtLedger::meRecovery);
    }

    public static CompletableFuture<Boolean> recover(MinecraftServer server, UUID hold, boolean capture) {
        var world = EconomyLifecycle.get(server);
        return world == null ? CompletableFuture.failedFuture(new IllegalStateException("Economy unavailable"))
                : world.submit(ledger -> ledger.meRecover(hold, capture));
    }
}

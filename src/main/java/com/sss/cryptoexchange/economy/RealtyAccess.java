package com.sss.cryptoexchange.economy;

import com.sss.cryptoeconomy.RealtyAccessSettings;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerPlayer;

/** One-time access in each save's virtual-USDT journal, separate from construction orders. */
public final class RealtyAccess {
    // Only this action uses this namespace. Each world has its own journal, so the key
    // remains valid even when a save is renamed or moved. Construction UUIDs use a different namespace.
    private static final UUID ACCESS_OPERATION = UUID.nameUUIDFromBytes(
            "crypto_economy:realty:access:v1".getBytes(StandardCharsets.UTF_8));
    private static final Status UNAVAILABLE = new Status(false, false, BigInteger.ZERO, 0);
    private static final Status FREE = new Status(true, true, BigInteger.ZERO, 0);

    private RealtyAccess() {}

    public record Status(boolean available, boolean unlocked, BigInteger balanceCents, long priceCents) {}
    public record Result(String code, Status status) {}
    record Fee(boolean enabled, long priceCents) {}

    private static Fee fee() {
        var settings = RealtyAccessSettings.snapshot();
        return new Fee(settings.feeEnabled(), settings.priceCents());
    }

    /** The alive, connected player on the logical server is the sole principal. */
    public static boolean supported(ServerPlayer player) {
        return player != null && player.level().getServer().isSameThread() && player.isAlive() && !player.isSpectator()
                && player.level().getServer().getPlayerList().getPlayer(player.getUUID()) == player;
    }

    /** Read-only. Opening the application, including when the fee is off, never changes the wallet. */
    public static Status status(ServerPlayer player) {
        if (!supported(player) || !RealtyAccessSettings.appEnabled()) return UNAVAILABLE;
        if (!fee().enabled()) return FREE;
        var world = EconomyLifecycle.get(player.level().getServer());
        if (world == null) return UNAVAILABLE;
        UUID owner = player.getUUID();
        try {
            return world.submit(ledger -> status(ledger, owner, fee())).join();
        } catch (CompletionException failure) {
            return fee().enabled() ? UNAVAILABLE : FREE;
        }
    }

    public static boolean unlocked(ServerPlayer player) { return status(player).unlocked(); }

    /** Server-only confirmation of the displayed fee, which is never used to set the debit amount. */
    public static Result confirm(ServerPlayer player, long agreedPriceCents) {
        if (!supported(player) || !RealtyAccessSettings.appEnabled()) return new Result("unavailable", UNAVAILABLE);
        if (!fee().enabled()) return new Result("already_unlocked", FREE);
        var world = EconomyLifecycle.get(player.level().getServer());
        if (world == null) return new Result("unavailable", UNAVAILABLE);
        UUID owner = player.getUUID();
        try {
            return world.submit(ledger -> confirm(ledger, owner, agreedPriceCents, RealtyAccess::fee)).join();
        } catch (CompletionException failure) {
            return fee().enabled() ? new Result("unavailable", UNAVAILABLE) : new Result("already_unlocked", FREE);
        }
    }

    static UUID receipt(UUID owner) { return GameWallet.receipt(owner, ACCESS_OPERATION); }

    static Status status(UsdtLedger ledger, UUID owner, Fee fee) {
        if (!fee.enabled()) return FREE;
        // A previous positive debit under this access-only receipt remains valid after price changes.
        boolean paid = ledger.hasGameWalletDebit(receipt(owner), owner);
        var cents = ledger.freeUsdt(owner).max(BigDecimal.ZERO).movePointRight(2)
                .setScale(0, RoundingMode.DOWN).toBigIntegerExact();
        return new Status(true, paid, cents, fee.priceCents());
    }

    static Result confirm(UsdtLedger ledger, UUID owner, long agreedPriceCents, Supplier<Fee> settings) throws IOException {
        Fee fee = settings.get();
        if (!fee.enabled()) return new Result("already_unlocked", FREE);
        Status current = status(ledger, owner, fee);
        if (current.unlocked()) return new Result("already_unlocked", current);
        Fee latest = settings.get();
        if (!latest.enabled()) return new Result("already_unlocked", FREE);
        if (fee.priceCents() != agreedPriceCents || !fee.equals(latest))
            return new Result("price_changed", status(ledger, owner, latest));
        if (current.balanceCents().compareTo(BigInteger.valueOf(fee.priceCents())) < 0)
            return new Result("insufficient_funds", current);
        ledger.gameWallet(receipt(owner), owner, BigDecimal.valueOf(fee.priceCents(), 2), BigDecimal.ZERO);
        return new Result("unlocked", status(ledger, owner, fee));
    }
}

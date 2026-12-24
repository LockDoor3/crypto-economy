package com.sss.cryptoexchange.economy;

import net.minecraft.server.MinecraftServer;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CompletionException;

/** Server-side adapter. All amounts passed by the minigames are integer cents of virtual USDT. */
public final class GameWallet {
    private GameWallet() {}

    public static BigInteger balance(MinecraftServer server, UUID player) {
        WorldEconomy world = EconomyLifecycle.get(server);
        if (world == null) return BigInteger.ZERO;
        try {
            return world.submit(ledger -> ledger.freeUsdt(player).max(BigDecimal.ZERO)
                    .movePointRight(2).setScale(0, RoundingMode.DOWN).toBigIntegerExact()).join();
        } catch (CompletionException failure) {
            return BigInteger.ZERO;
        }
    }

    public static java.util.concurrent.CompletableFuture<BigDecimal> availableAsync(MinecraftServer server,UUID player){
        WorldEconomy world=EconomyLifecycle.get(server);
        return world==null?java.util.concurrent.CompletableFuture.completedFuture(null)
                :world.submit(ledger->ledger.freeUsdt(player).max(BigDecimal.ZERO));
    }

    /** Registers on the server thread; initial read and subsequent changes use the same ledger worker. */
    public static void watchHud(net.minecraft.server.level.ServerPlayer player,boolean enabled,
                                java.util.function.Consumer<BigDecimal> send){
        var world=EconomyLifecycle.get(player.level().getServer());
        if(world==null)return;
        var id=player.getUUID();
        if(!enabled){
            world.hudFeed.remove(id,player.connection);
            return;
        }
        world.hudFeed.start(id,player.connection,send);
        world.submit(ledger->{world.hudFeed.sample(ledger,id);return null;});
    }

    static UUID receipt(UUID player, UUID operationId) {
        return UUID.nameUUIDFromBytes(("crypto_economy:game:" + player + ":" + operationId)
                .getBytes(StandardCharsets.UTF_8));
    }

    public enum ReceiptStatus { APPLIED, ABSENT, UNAVAILABLE }

    /** Only ABSENT means that an authoritative read completed and found no receipt. */
    public static ReceiptStatus receiptStatus(MinecraftServer server, UUID player, UUID operationId) {
        WorldEconomy world = EconomyLifecycle.get(server);
        if (world == null || player == null || operationId == null) return ReceiptStatus.UNAVAILABLE;
        try {
            return world.submit(ledger -> ledger.hasGameWalletChange(receipt(player, operationId), player)).join()
                    ? ReceiptStatus.APPLIED : ReceiptStatus.ABSENT;
        } catch (CompletionException failure) {
            return ReceiptStatus.UNAVAILABLE;
        }
    }

    /** Compatibility convenience for callers that need only a confirmed positive receipt. */
    public static boolean hasApplied(MinecraftServer server, UUID player, UUID operationId) {
        return receiptStatus(server, player, operationId) == ReceiptStatus.APPLIED;
    }

    /** Returns true for a fresh change or an identical previously persisted operation. */
    public static boolean change(MinecraftServer server, UUID player, UUID operationId,
                                 BigInteger debit, BigInteger credit) {
        WorldEconomy world = EconomyLifecycle.get(server);
        if (world == null || player == null || operationId == null || debit == null || credit == null
                || debit.signum() < 0 || credit.signum() < 0) return false;
        UUID id = receipt(player, operationId);
        try {
            world.submit(ledger -> {
                ledger.gameWallet(id, player, new BigDecimal(debit, 2), new BigDecimal(credit, 2));
                return null;
            }).join();
            return true;
        } catch (CompletionException failure) {
            return false;
        }
    }
}

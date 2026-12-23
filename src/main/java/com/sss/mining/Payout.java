package com.sss.mining;

import com.sss.cryptoexchange.economy.MiningWallet;
import net.minecraft.server.MinecraftServer;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

final class Payout {
    static CompletableFuture<BigDecimal> submit(MinecraftServer server, UUID user, String symbol,
                                               BigDecimal paid, BigDecimal due) {
        return MiningWallet.credit(server, user, symbol, paid, due);
    }
}

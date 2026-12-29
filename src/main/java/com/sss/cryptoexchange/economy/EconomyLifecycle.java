package com.sss.cryptoexchange.economy;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.sss.cryptoeconomy.CryptoEconomy;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.IdentityHashMap;
import java.util.Map;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.UUID;

@EventBusSubscriber(modid = CryptoEconomy.ID)
public final class EconomyLifecycle {
    private static final Map<MinecraftServer, WorldEconomy> WORLDS = new IdentityHashMap<>();

    private EconomyLifecycle() {}

    @SubscribeEvent
    public static void start(ServerStartingEvent event) {
        MinecraftServer server = event.getServer();
        try {
            var directory = com.sss.cryptoeconomy.WorldDataPaths.prepare(server.getWorldPath(LevelResource.ROOT),net.neoforged.fml.ModList.get()::isLoaded);
            WORLDS.put(server, new WorldEconomy(server, directory.resolve(com.sss.cryptoeconomy.WorldDataPaths.JOURNAL)));
        } catch (IOException failure) {
            // Do not open an empty economy if existing data could not be moved safely.
            throw new UncheckedIOException("Cannot safely prepare Crypto Economy world data", failure);
        }
    }

    @SubscribeEvent
    public static void stop(ServerStoppingEvent event) {
        com.sss.gambling.GamblingServer.beforeEconomyStop(event.getServer());
        WorldEconomy economy = WORLDS.remove(event.getServer());
        if (economy != null) {
            economy.close();
        }
    }

    public static LiteralArgumentBuilder<CommandSourceStack> commandTree() {
        return EconomyCommands.tree();
    }

    @SubscribeEvent
    public static void serverTick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 20 != 0) return;
        WorldEconomy economy = get(server);
        if (economy != null) economy.marketConnectionTick();
    }

    @SubscribeEvent
    public static void loadPlayer(PlayerEvent.LoadFromFile event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        WorldEconomy economy = get(player.level().getServer());
        if (economy == null) {
            throw new IllegalStateException("Exchange recovery not initialized");
        }
        UsdtLedger ledger = economy.loadedLedger();
        UUID id = player.getUUID();
        UsdtLedger.Entry pending = ledger.pendingExchange(id);
        UUID pendingId = pending == null ? null : pending.id();
        try {
            UUID marker = EmcCheckpoint.restore(player, event.getPlayerDirectory().toPath(),
                    ledger.committedMarker(id), pendingId);
            if (pending != null) {
                economy.submit(storage -> {
                    storage.finishExchange(pending, pending.id().equals(marker));
                    return null;
                });
            }
        } catch (IOException error) {
            // Continuing login with an older EMC snapshot would invalidate an acknowledged exchange.
            throw new UncheckedIOException("Cannot verify Crypto Exchange checkpoint for " + id, error);
        }
    }

    @SubscribeEvent
    public static void clonePlayer(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer) {
            EmcCheckpoint.preserveMarker(event.getOriginal(), event.getEntity());
        }
    }

    @SubscribeEvent
    public static void playerJoined(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            WorldEconomy economy = get(player.level().getServer());
            if (economy != null) {
                // Initialize the published mode on the authoritative server thread, even in a private solo world.
                com.sss.cryptoeconomy.teams.TeamData.effectiveAvailable(player.level().getServer());
                economy.transferChat.deliver(player.level().getServer(), economy, player.getUUID());
            }
        }
    }

    @SubscribeEvent
    public static void playerLeft(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            WorldEconomy economy = get(player.level().getServer());
            if (economy != null) {
                economy.hudFeed.remove(player.getUUID(),player.connection);
                economy.transferDrafts.remove(player.getUUID());
                economy.futuresDrafts.remove(player.getUUID());
            }
        }
    }

    public static java.util.concurrent.CompletableFuture<Void> changeLiveCrypto(MinecraftServer server,boolean enabled){
        return changeConfig(server, enabled, null);
    }

    /** Serialize the server settings file write with any access confirmations and market operations. */
    public static java.util.concurrent.CompletableFuture<Void> changeConfig(MinecraftServer server, boolean enabled,
            com.sss.cryptoeconomy.RealtyAccessSettings.Settings realty) {
        return changeConfig(server,enabled,realty,null,null);
    }

    public static java.util.concurrent.CompletableFuture<Void> changeConfig(MinecraftServer server,boolean enabled,
            com.sss.cryptoeconomy.RealtyAccessSettings.Settings realty,java.math.BigDecimal miningMultiplier,Boolean miningEnabled){
        var economy=get(server);
        if(economy==null)return java.util.concurrent.CompletableFuture.failedFuture(new IllegalStateException("Economy unavailable"));
        // Queue the transition with settlements so old requests cannot cross it.
        return economy.submit(storage->{
            var setting=com.sss.cryptoexchange.ExchangeConfig.LIVE_CRYPTO;
            boolean previous=setting.get();
            if(previous!=enabled) setting.set(enabled);
            try {
                Runnable persist=()->{
                    if (realty == null) com.sss.cryptoeconomy.UnifiedConfig.serverSpec().save();
                    else com.sss.cryptoeconomy.RealtyAccessSettings.save(realty);
                };
                if(miningMultiplier==null&&miningEnabled==null)persist.run();
                else com.sss.cryptoeconomy.MiningPayoutSettings.save(miningMultiplier,miningEnabled,persist);
            } catch (RuntimeException failure) {
                if (previous != enabled) setting.set(previous);
                throw failure;
            }
            economy.markets.liveCryptoEnabled();
            return null;
        });
    }

    static WorldEconomy get(MinecraftServer server) {
        return WORLDS.get(server);
    }
}

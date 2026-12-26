package com.sss.cryptoeconomy;

import com.sss.mining.MiningOwnerTooltip;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Read-only, server-owned name for a placed machine. No wallet/research or recipient data. */
public final class BlockOwnerTooltip {
    public record Identity(UUID uuid, String savedName) {}
    static final String UNKNOWN = "?";
    static final String UNASSIGNED = "-";
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private BlockOwnerTooltip() {}

    static boolean validName(String name) {
        return name != null && name.length() <= 16 && NAME.matcher(name).matches();
    }

    static Identity identity(ServerLevel level, BlockPos pos, BlockEntity entity) {
        if (entity == null || entity.isRemoved() || entity.getLevel() != level || !entity.getBlockPos().equals(pos)
                || !level.getServer().isSameThread() || !level.hasChunkAt(pos) || level.getBlockEntity(pos) != entity)
            return null;
        var state = level.getBlockState(pos);
        if (entity instanceof MarketInterfaceEntity market
                && (state.is(CryptoEconomy.MARKET_BLOCK.get()) || state.is(CryptoEconomy.ADVANCED_MARKET_BLOCK.get())))
            return market.ownerForTooltip();
        if (entity instanceof MeMarketInterfaceEntity market && state.is(CryptoEconomy.ME_MARKET_BLOCK.get()))
            return new Identity(market.owner(), market.ownerName());
        return MiningOwnerTooltip.identity(level, pos, entity);
    }

    /** Null suppresses the line for unrelated or stale entities. Only this label is sent to Jade. */
    static String wireLabel(ServerLevel level, BlockPos pos, BlockEntity entity) {
        Identity identity = identity(level, pos, entity);
        if (identity == null) return null;
        if (identity.uuid() == null) return UNASSIGNED;
        var server = level.getServer();
        var online = server.getPlayerList().getPlayer(identity.uuid());
        if (online != null && !(online instanceof FakePlayer) && validName(online.getGameProfile().name()))
            return online.getGameProfile().name();
        // UUID lookup on Minecraft's local profile cache is in-memory. Never resolve a
        // username remotely and never mutate block ownership/saved name while hovering.
        var cache = server.services().nameToIdCache();
        if (cache != null) {
            var name = cache.get(identity.uuid()).map(NameAndId::name).orElse(null);
            if (validName(name)) return name;
        }
        return validName(identity.savedName()) ? identity.savedName() : UNKNOWN;
    }

    static Component component(String value) {
        Component name;
        if (validName(value)) name = Component.literal(value).withStyle(ChatFormatting.GREEN);
        else if (UNKNOWN.equals(value)) name = Component.translatable("crypto_economy.market.owner_unknown");
        else if (UNASSIGNED.equals(value)) name = Component.translatable("crypto_economy.market.owner_unassigned");
        else return null;
        return Component.translatable("crypto_economy.market.owner_label", name).withStyle(ChatFormatting.GRAY);
    }
}

package com.sss.cryptoeconomy;

import com.sss.mining.Mining;
import com.sss.mining.Wire;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** Read-only, server-authenticated report for the current player at this laptop. */
public final class MiningPayoutMenu extends AbstractContainerMenu {
    static final int BACK = 0;
    private static final int SYNC_INTERVAL = 20;
    private static final String[] ASSETS = {"BTC", "ETH", "BNB", "SOL", "XRP", "DOGE", "TRX", "ADA", "AVAX"};
    private static final int MAX_HISTORY = 100, MAX_AMOUNT = 80;
    private final BlockPos laptop;
    private final UUID session;
    private final ServerPlayer viewer;
    private final LaptopOrigin origin;
    private Snapshot snapshot;
    private int lastSyncTick;

    record Total(String asset, String amount, String credited, String spotPrice) {}
    record Entry(long time, String asset, String amount) {}
    record Snapshot(List<Total> totals, List<Entry> history, boolean queued, boolean active,
                    boolean previousMinute, int remaining) {}

    private MiningPayoutMenu(int id, BlockPos laptop, UUID session, ServerPlayer viewer, Snapshot snapshot) {
        super(CryptoEconomy.PAYOUT_MENU.get(), id);
        this.laptop = laptop;
        this.session = session;
        this.viewer = viewer;
        this.origin = viewer == null ? null : new LaptopOrigin(viewer.level(), laptop);
        this.snapshot = snapshot;
        this.lastSyncTick = viewer == null ? 0 : viewer.tickCount;
    }

    Snapshot snapshot() { return snapshot; }

    static boolean open(ServerPlayer player, BlockPos laptop) {
        if (!LaptopMenu.canUse(player, laptop)) return false;
        BlockPos anchor = laptop == null ? null : laptop.immutable();
        UUID session = UUID.randomUUID();
        Snapshot snapshot = ownSnapshot(Mining.payoutView(player));
        player.openMenu(LaptopMenuProvider.forLaptop(player,true,
            (id, inventory, ignored) -> new MiningPayoutMenu(id, anchor, session, player, snapshot),
            Component.translatableWithFallback("crypto_economy.mining_payout.title", "Mining payouts")),
            buffer -> write(buffer, anchor, session, snapshot));
        return true;
    }

    static MiningPayoutMenu fromNetwork(int id, Inventory ignored, FriendlyByteBuf buffer) {
        BlockPos laptop = buffer.readBoolean() ? buffer.readBlockPos() : null;
        UUID session = buffer.readUUID();
        boolean queued = buffer.readBoolean(), active = buffer.readBoolean(), previousMinute = buffer.readBoolean();
        int remaining = buffer.readVarInt(), count = buffer.readVarInt();
        if (remaining < 0 || remaining > 60 || count < 0 || count > MAX_HISTORY)
            throw new IllegalArgumentException("Invalid mining payout report");
        List<Total> totals = new ArrayList<>(ASSETS.length);
        for (String asset : ASSETS) totals.add(new Total(asset, buffer.readUtf(MAX_AMOUNT), buffer.readUtf(MAX_AMOUNT), buffer.readUtf(MAX_AMOUNT)));
        List<Entry> history = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            long time = buffer.readLong();
            int asset = buffer.readUnsignedByte();
            if (asset >= ASSETS.length) throw new IllegalArgumentException("Invalid mining asset");
            history.add(new Entry(time, ASSETS[asset], buffer.readUtf(MAX_AMOUNT)));
        }
        return new MiningPayoutMenu(id, laptop, session, null,
            new Snapshot(List.copyOf(totals), List.copyOf(history), queued, active, previousMinute, remaining));
    }

    private static Snapshot ownSnapshot(CompoundTag data) {
        List<Total> totals = new ArrayList<>(ASSETS.length);
        var prices=data.getCompoundOrEmpty("SpotPrices");
        for (String asset : ASSETS) totals.add(new Total(asset, amount(data.getStringOr(asset, ""), "0"),
            amount(data.getStringOr("Paid_" + asset, ""), "0"),amount(prices.getStringOr(asset, ""),"-")));
        var rows = com.sss.cryptoeconomy.PortNbt.list(data,"History", Tag.TAG_COMPOUND);
        List<Entry> history = new ArrayList<>();
        for (int i = 0; i < Math.min(rows.size(), MAX_HISTORY); i++) {
            var row = rows.getCompoundOrEmpty(i);
            int asset = row.getIntOr("Coin", 0);
            if (asset >= 0 && asset < ASSETS.length)
                history.add(new Entry(row.getLongOr("Time", 0L), ASSETS[asset], amount(row.getStringOr("Amount", ""), "-")));
        }
        return new Snapshot(List.copyOf(totals), List.copyOf(history), data.getBooleanOr("Queued", false),
            data.getBooleanOr("MinuteActive", false), data.getBooleanOr("PreviousMinute", false) && !history.isEmpty(),
            Math.max(0, Math.min(60, data.getIntOr("MinuteSeconds", 0))));
    }

    private static String amount(String raw, String missing) {
        if (raw.isEmpty()) return missing;
        if (raw.length() > MAX_AMOUNT || !raw.matches("[0-9]+(?:[.][0-9]+)?")) return "-";
        String display = new BigDecimal(raw).stripTrailingZeros().toPlainString();
        return display.length() <= MAX_AMOUNT ? display : "-";
    }

    private static void write(FriendlyByteBuf target, BlockPos anchor, UUID session, Snapshot snapshot) {
        target.writeBoolean(anchor != null);
        if (anchor != null) target.writeBlockPos(anchor);
        target.writeUUID(session);
        target.writeBoolean(snapshot.queued());
        target.writeBoolean(snapshot.active());
        target.writeBoolean(snapshot.previousMinute());
        target.writeVarInt(snapshot.remaining());
        target.writeVarInt(snapshot.history().size());
        for (var total : snapshot.totals()) {
            target.writeUtf(total.amount(), MAX_AMOUNT);
            target.writeUtf(total.credited(), MAX_AMOUNT);
            target.writeUtf(total.spotPrice(), MAX_AMOUNT);
        }
        for (var entry : snapshot.history()) {
            target.writeLong(entry.time());
            target.writeByte(java.util.Arrays.asList(ASSETS).indexOf(entry.asset()));
            target.writeUtf(entry.amount(), MAX_AMOUNT);
        }
    }

    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (viewer == null || viewer.containerMenu != this || !stillValid(viewer)
                || viewer.tickCount - lastSyncTick < SYNC_INTERVAL) return;
        lastSyncTick = viewer.tickCount;
        CompoundTag report = Mining.payoutView(viewer);
        Snapshot next = ownSnapshot(report);
        if (next.equals(snapshot)) return;
        snapshot = next;
        var payload = new CompoundTag();
        com.sss.cryptoeconomy.PortNbt.putUuid(payload,"PayoutSession", session);
        payload.putLong("PayoutAnchor", anchorKey());
        payload.put("PayoutReport", report);
        Wire.sendPayout(viewer, containerId, payload);
    }

    /** Receives only the active view's state; a reused menu ID is not a session ID. */
    public void receiveUpdate(CompoundTag data) {
        if (viewer == null && com.sss.cryptoeconomy.PortNbt.hasUuid(data,"PayoutSession") && session.equals(com.sss.cryptoeconomy.PortNbt.uuid(data,"PayoutSession"))
                && com.sss.cryptoeconomy.PortNbt.contains(data,"PayoutAnchor", Tag.TAG_LONG) && data.getLongOr("PayoutAnchor", 0L) == anchorKey()
                && com.sss.cryptoeconomy.PortNbt.contains(data,"PayoutReport", Tag.TAG_COMPOUND)) {
            snapshot = ownSnapshot(data.getCompoundOrEmpty("PayoutReport"));
        }
    }

    private long anchorKey() { return laptop == null ? 0L : laptop.asLong(); }

    boolean at(BlockPos pos) { return laptop != null && laptop.equals(pos); }

    @Override public boolean stillValid(Player player) {
        return player instanceof ServerPlayer serverPlayer
                ? serverPlayer == viewer && origin != null && origin.valid(serverPlayer)
                : viewer == null && player.isAlive();
    }

    @Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }

    @Override public boolean clickMenuButton(Player player, int action) {
        if (!(player instanceof ServerPlayer sender) || sender.containerMenu != this || !stillValid(sender)) return false;
        if (action == BACK) {
            LaptopMenu.openLauncher(sender, laptop);
            return true;
        }
        return false;
    }
}

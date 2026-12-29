package com.sss.cryptoeconomy;

import com.sss.cryptoexchange.economy.MeMarketWallet;
import java.math.BigInteger;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.IItemHandler;

final class MeMarketInterfaceEntity extends BlockEntity {
    // Forge 1.20.1 IItemHandler has explicit simulate; both actual API paths use one
    // durable shop debit. Simulations do not spend this budget or write a journal.
    private static final int WRITES_PER_TICK = 32, PER_OWNER = 24;
    private static final Map<MinecraftServer, WriteBudget> BUDGETS = new WeakHashMap<>();
    private static final class WriteBudget {
        int tick = Integer.MIN_VALUE, total;
        final Map<UUID, Integer> owners = new java.util.HashMap<>();
        boolean acquire(int now, UUID owner) {
            if (tick != now) { tick = now; total = 0; owners.clear(); }
            int personal = owners.getOrDefault(owner, 0);
            if (total >= WRITES_PER_TICK || personal >= PER_OWNER) return false;
            owners.put(owner, personal + 1); total++; return true;
        }
    }

    private UUID owner;
    private String ownerName = "";
    private boolean buyingEnabled;
    private final IItemHandler port = new Port();
    private LazyOptional<IItemHandler> automation = LazyOptional.of(() -> port);
    private LazyOptional<Object> aeStorage = LazyOptional.empty();
    private boolean triedAeStorage;

    MeMarketInterfaceEntity(BlockPos pos, BlockState state) { super(CryptoEconomy.ME_MARKET_ENTITY.get(), pos, state); }

    void placedBy(ServerPlayer placer) {
        owner = placer == null ? null : placer.getUUID();
        ownerName = placer == null ? "" : placer.getGameProfile().getName();
        buyingEnabled = false;
        if (placer != null) ShopResearch.syncMarket(placer);
        setChanged();
    }

    private static boolean genuine(Player player) {
        return player != null && !player.isSpectator() && !(player instanceof FakePlayer);
    }
    boolean canBreak(Player player) { return genuine(player) && MarketBlockAccess.mayBreak(owner, player.getUUID()); }
    boolean isOwner(Player player) { return genuine(player) && owner != null && owner.equals(player.getUUID()); }
    boolean buyingEnabled() { return buyingEnabled; }
    UUID owner() { return owner; }
    String ownerName() { return ownerName; }

    boolean toggleBuying(ServerPlayer player) {
        if (!isOwner(player) || isRemoved() || !(level instanceof ServerLevel server)
                || player.serverLevel() != server || !server.getServer().isSameThread()
                || !server.hasChunkAt(worldPosition) || server.getBlockEntity(worldPosition) != this)
            return false;
        if (!buyingEnabled && !MeMarketSettings.enabled()) return false;
        buyingEnabled = !buyingEnabled;
        setChanged();
        return true;
    }

    Component ownerDisplay(ServerPlayer viewer) {
        if (owner == null) return Component.translatable("crypto_economy.market.owner_unassigned");
        var server = viewer.serverLevel().getServer();
        var online = server.getPlayerList().getPlayer(owner);
        String known = online == null ? null : online.getGameProfile().getName();
        if ((known == null || known.isBlank()) && server.getProfileCache() != null)
            known = server.getProfileCache().get(owner).map(com.mojang.authlib.GameProfile::getName).orElse(null);
        if (known != null && !known.isBlank() && !known.equals(ownerName)) {
            ownerName = known;
            setChanged();
        }
        return ownerName.isBlank() ? Component.translatable("crypto_economy.market.owner_unknown") : Component.literal(ownerName);
    }

    private ServerLevel activeLevel() {
        if (isRemoved() || owner == null || !buyingEnabled || !(level instanceof ServerLevel server)
                || !server.getServer().isSameThread() || !MeMarketSettings.enabled()
                || !server.hasChunkAt(worldPosition) || server.getBlockEntity(worldPosition) != this) return null;
        return server;
    }

    private MeMarketCatalog.View view(ServerLevel server) { return MeMarketCatalog.view(server, owner); }
    private BigInteger available(ServerLevel server) { return view(server).available(server.getServer(), owner); }
    private MeMarketCatalog.Row liveRow(ServerLevel server, ItemStack stack) {
        if (stack == null || stack.isEmpty() || !MeMarketCatalog.ready(server, owner)
                || !ShopResearch.knowsMarket(server, owner, stack)) return null;
        return MeMarketCatalog.live(server.getServer(), stack);
    }
    private long amount(ServerLevel server, MeMarketCatalog.Row row, long requested) {
        return row == null ? 0 : row.price().affordable(available(server), requested);
    }

    List<MeMarketCatalog.Available> availableStacks() {
        var server = activeLevel();
        return server == null ? List.of() : view(server).stacks(server.getServer(), owner);
    }

    long aeExtract(ItemStack stack, long requested, boolean simulate) {
        var server = activeLevel();
        if (server == null || requested <= 0 || stack == null || stack.isEmpty()) return 0;
        var row = view(server).index.get(MeMarketCatalog.Key.of(stack));
        return extract(server, row, Math.min(requested, Integer.MAX_VALUE), simulate);
    }

    private long extract(ServerLevel server, MeMarketCatalog.Row displayed, long requested, boolean simulate) {
        if (displayed == null || requested <= 0) return 0;
        if (simulate) return amount(server, displayed, requested);
        var live = liveRow(server, displayed.stack());
        if (live == null || !live.key().equals(displayed.key()) || !live.price().equals(displayed.price())
                || amount(server, live, requested) == 0) return 0;
        var mc = server.getServer();
        if (!BUDGETS.computeIfAbsent(mc, ignored -> new WriteBudget()).acquire(mc.getTickCount(), owner)) return 0;
        // Since IItemHandler#extractItem(false) / AE2 MODULATE are final operations,
        // authorize and force the actual debit before handing a single item to the caller.
        var paid = MeMarketWallet.purchase(mc, owner, live.price(), requested);
        if (paid == null) return 0;
        try { ShopSaleHistory.recordPurchase(mc, owner, paid.receipt(), live.stack(), paid.count()); }
        catch (RuntimeException unavailable) {
            com.mojang.logging.LogUtils.getLogger().warn("ME market item history unavailable for completed purchase {}", paid.receipt(), unavailable);
        }
        return paid.count();
    }

    private final class Port implements IItemHandler {
        @Override public int getSlots() {
            var server = activeLevel();
            return server == null ? 0 : view(server).slots.size();
        }

        @Override public ItemStack getStackInSlot(int slot) {
            var server = activeLevel();
            if (server == null) return ItemStack.EMPTY;
            var row = view(server).row(slot);
            int count = (int)amount(server, row, Integer.MAX_VALUE);
            return row == null || count <= 0 ? ItemStack.EMPTY : row.stack().copyWithCount(count);
        }

        @Override public boolean isItemValid(int slot, ItemStack stack) { return false; }
        @Override public int getSlotLimit(int slot) { return 0; }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }

        @Override public ItemStack extractItem(int slot, int requested, boolean simulate) {
            var server = activeLevel();
            if (server == null || requested <= 0) return ItemStack.EMPTY;
            var row = view(server).row(slot);
            if (row == null) return ItemStack.EMPTY;
            // IItemHandler's extraction result is a real ItemStack, bounded by its stack maximum.
            int count = (int)extract(server, row, Math.min(requested, row.stack().getMaxStackSize()), simulate);
            return count <= 0 ? ItemStack.EMPTY : row.stack().copyWithCount(count);
        }
    }

    @Override public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        if (!isRemoved()) {
            if (cap == ForgeCapabilities.ITEM_HANDLER) return automation.cast();
            if (MeMarketAeIntegration.matches(cap)) {
                if (!triedAeStorage) {
                    triedAeStorage = true;
                    Object storage = MeMarketAeIntegration.create(this);
                    if (storage != null) aeStorage = LazyOptional.of(() -> storage);
                }
                return aeStorage.cast();
            }
        }
        return super.getCapability(cap, side);
    }
    @Override public void invalidateCaps() {
        super.invalidateCaps();
        automation.invalidate(); aeStorage.invalidate();
    }
    @Override public void reviveCaps() {
        super.reviveCaps();
        automation = LazyOptional.of(() -> port); aeStorage = LazyOptional.empty(); triedAeStorage = false;
    }

    // Ordinary players cannot supply authoritative ownership from a BlockEntityTag;
    // a real new placement additionally overwrites any operator-provided tag.
    @Override public boolean onlyOpCanSetNbt() { return true; }

    @Override protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        if (owner != null) {
            tag.putUUID("Owner", owner);
            if (!ownerName.isBlank()) tag.putString("OwnerName", ownerName);
        }
        tag.putBoolean("BuyEnabled", buyingEnabled);
    }
    @Override public void load(CompoundTag tag) {
        super.load(tag);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        String name = tag.getString("OwnerName");
        ownerName = owner != null && name.matches("[A-Za-z0-9_]{1,16}") ? name : "";
        buyingEnabled = owner != null && tag.getBoolean("BuyEnabled");
    }
}

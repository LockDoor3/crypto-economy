package com.sss.cryptoeconomy;

import com.sss.cryptoexchange.economy.MeMarketWallet;
import java.math.BigInteger;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.items.IItemHandler;

final class MeMarketInterfaceEntity extends BlockEntity {
    // All generic/modded transactions share this small write budget. AE2's optional public
    // MEStorage API does its read-only simulations without any durable reservation.
    private static final int GENERIC_WRITES_PER_TICK = 8, DIRECT_WRITES_PER_TICK = 32;
    private static final int GENERIC_PER_OWNER = 6, DIRECT_PER_OWNER = 24;
    private static final Map<MinecraftServer, WriteBudget> BUDGETS = new WeakHashMap<>();
    private static final class WriteBudget {
        int tick = Integer.MIN_VALUE, generic, direct;
        final Map<UUID, Integer> ownerGeneric = new java.util.HashMap<>(), ownerDirect = new java.util.HashMap<>();
        boolean acquire(int now, UUID owner, boolean simulateAware) {
            if (tick != now) { tick = now; generic = direct = 0; ownerGeneric.clear(); ownerDirect.clear(); }
            var owners = simulateAware ? ownerDirect : ownerGeneric;
            int personal = owners.getOrDefault(owner, 0);
            if (simulateAware ? direct >= DIRECT_WRITES_PER_TICK || personal >= DIRECT_PER_OWNER
                    : generic >= GENERIC_WRITES_PER_TICK || personal >= GENERIC_PER_OWNER) return false;
            owners.put(owner, personal + 1);
            if (simulateAware) direct++; else generic++;
            return true;
        }
    }

    private UUID owner;
    private String ownerName = "";
    private boolean buyingEnabled;
    private final IItemHandler port = new Port();
    private Object aeStorage;
    private boolean triedAeStorage;

    MeMarketInterfaceEntity(BlockPos pos, BlockState state) { super(CryptoEconomy.ME_MARKET_ENTITY.get(), pos, state); }

    void placedBy(ServerPlayer placer) {
        // Called only by successful new block placement, after vanilla item component data.
        // Never allow an item's cosmetic previous owner (or supplied block NBT) to bind it.
        owner = placer == null ? null : placer.getUUID();
        ownerName = placer == null ? "" : placer.getGameProfile().getName();
        buyingEnabled = false;
        if (placer != null) ShopResearch.syncMarket(placer);
        setChanged();
    }

    private static boolean genuine(Player player) {
        return player != null && !player.isSpectator() && !(player instanceof net.neoforged.neoforge.common.util.FakePlayer);
    }

    boolean canBreak(Player player) { return genuine(player) && MarketBlockAccess.mayBreak(owner, player.getUUID()); }
    boolean isOwner(Player player) { return genuine(player) && owner != null && owner.equals(player.getUUID()); }
    boolean buyingEnabled() { return buyingEnabled; }

    /** Physical access to automation must be protected by the owner after opting in. */
    boolean toggleBuying(ServerPlayer player) {
        if (!isOwner(player) || isRemoved() || !(level instanceof ServerLevel server)
                || player.level() != server || !server.getServer().isSameThread()
                || !server.hasChunkAt(worldPosition) || server.getBlockEntity(worldPosition) != this)
            return false;
        if (!buyingEnabled && !MeMarketSettings.enabled()) return false;
        buyingEnabled = !buyingEnabled;
        setChanged();
        return true;
    }
    UUID owner() { return owner; }
    String ownerName() { return ownerName; }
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

    private MeMarketCatalog.Row row(ServerLevel server, int index) {
        var keys = MeMarketCatalog.slotKeys();
        return index >= 0 && index < keys.size() ? view(server).index.get(keys.get(index)) : null;
    }

    private MeMarketCatalog.Row liveRow(ServerLevel server, MeMarketKey resource) {
        if (resource == null || resource.isEmpty() || !MeMarketCatalog.ready(server, owner)
                || !ShopResearch.knowsMarket(server, owner, resource.toStack())) return null;
        return MeMarketCatalog.live(server.getServer(), resource);
    }

    long visibleAmount(ServerLevel server, MeMarketCatalog.Row row) {
        return row == null ? 0 : row.price().affordable(available(server), Long.MAX_VALUE);
    }

    Map<MeMarketKey, Long> availableStacks() {
        var server = activeLevel();
        return server == null ? Map.of() : view(server).stacks(server.getServer(), owner);
    }

    long aeExtract(MeMarketKey resource, long requested, boolean simulate) {
        var server = activeLevel();
        if (server == null || requested <= 0 || resource == null || resource.isEmpty()) return 0;
        // Item history uses int counts; a large ME request can retrieve the remaining
        // quantity in further calls without truncating the recorded purchase count.
        requested = Math.min(requested, Integer.MAX_VALUE);
        var displayed = view(server).index.get(resource);
        if (displayed == null) return 0;
        if (simulate) return displayed.price().affordable(available(server), requested);
        var row = liveRow(server, resource);
        if (row == null || !row.equals(displayed)) return 0;
        if (row.price().affordable(available(server), requested) == 0 || !writeAllowed(server, true)) return 0;
        var paid = MeMarketWallet.purchase(server.getServer(), owner, row.price(), requested);
        if (paid == null) return 0;
        recordPaid(server, owner, paid.receipt(), resource, paid.count());
        return paid.count();
    }

    private boolean writeAllowed(ServerLevel server, boolean aware) {
        var mc = server.getServer();
        return BUDGETS.computeIfAbsent(mc, unused -> new WriteBudget()).acquire(mc.getTickCount(), owner, aware);
    }

    private static void recordPaid(ServerLevel server, UUID payer, UUID receipt, MeMarketKey resource, long count) {
        // Item history is display only and currently bounded to int. The wallet always
        // uses exact long quantity * bundle price; history must not authorize delivery.
        try { ShopSaleHistory.record(server.getServer(), payer, receipt, resource.toStack(), (int)Math.min(Integer.MAX_VALUE, count)); }
        catch (RuntimeException unavailable) {
            com.mojang.logging.LogUtils.getLogger().warn("ME market item history unavailable for completed purchase {}", receipt, unavailable);
        }
    }

    private final class Port implements IItemHandler {
        @Override public int getSlots() {
            return activeLevel() == null ? 0 : MeMarketCatalog.slotKeys().size();
        }
        @Override public ItemStack getStackInSlot(int index) {
            var server = activeLevel();
            var row = server == null ? null : row(server,index);
            long count = server == null ? 0 : visibleAmount(server,row);
            return count<=0 ? ItemStack.EMPTY : row.resource().toStack().copyWithCount((int)Math.min(count,Integer.MAX_VALUE));
        }
        @Override public boolean isItemValid(int index,ItemStack item) { return false; }
        @Override public int getSlotLimit(int index) {
            var server=activeLevel();
            return server==null || row(server,index)==null ? 0 : Integer.MAX_VALUE;
        }
        @Override public ItemStack insertItem(int index, ItemStack stack, boolean simulate) { return stack; }
        @Override public ItemStack extractItem(int index,int amount,boolean simulate) {
            var server=activeLevel();
            if (server==null || amount<=0) return ItemStack.EMPTY;
            var displayed=row(server,index);
            if(displayed==null) return ItemStack.EMPTY;
            var stack=displayed.resource().toStack();
            // The older API explicitly distinguishes simulations. Use the same durable
            // settlement for AE2 and IItemHandler; no IO or ledger writes for simulations.
            long n=aeExtract(displayed.resource(),Math.min(amount,stack.getMaxStackSize()),simulate);
            return n<=0 ? ItemStack.EMPTY : stack.copyWithCount((int)n);
        }
    }

    static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, CryptoEconomy.ME_MARKET_ENTITY.get(),
                (entity, side) -> entity.isRemoved() ? null : entity.port);
        MeMarketAeIntegration.register(event);
    }

    Object aeStorage(java.util.function.Supplier<Object> factory) {
        if (!triedAeStorage) { triedAeStorage = true; aeStorage = factory.get(); }
        return aeStorage;
    }

    @Override public boolean onlyOpCanSetNbt() { return true; }
    @Override protected void saveAdditional(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag,registries);
        if(owner!=null) {
            tag.putUUID("Owner",owner);
            if(!ownerName.isBlank())tag.putString("OwnerName",ownerName);
        }
        tag.putBoolean("BuyEnabled",buyingEnabled);
    }
    @Override protected void loadAdditional(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag,registries);
        owner=tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        String name=tag.getString("OwnerName");
        ownerName=owner!=null && name.matches("[A-Za-z0-9_]{1,16}") ? name : "";
        buyingEnabled=owner!=null && tag.getBoolean("BuyEnabled");
    }
}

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
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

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
    private final ResourceHandler<ItemResource> port = new Port();
    private final MeMarketJournal journal = new MeMarketJournal();
    private Object aeStorage;
    private boolean triedAeStorage;

    MeMarketInterfaceEntity(BlockPos pos, BlockState state) { super(CryptoEconomy.ME_MARKET_ENTITY.get(), pos, state); }

    void placedBy(ServerPlayer placer) {
        // Called only by successful new block placement, after vanilla item component data.
        // Never allow an item's cosmetic previous owner (or supplied block NBT) to bind it.
        owner = placer == null ? null : placer.getUUID();
        ownerName = placer == null ? "" : placer.getGameProfile().name();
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
        var server = viewer.level().getServer();
        var online = server.getPlayerList().getPlayer(owner);
        String known = online == null ? null : online.getGameProfile().name();
        if ((known == null || known.isBlank()) && server.services().nameToIdCache() != null)
            known = server.services().nameToIdCache().get(owner).map(net.minecraft.server.players.NameAndId::name).orElse(null);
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
        var list = view(server).rows;
        return index >= 0 && index < list.size() ? list.get(index) : null;
    }

    private MeMarketCatalog.Row liveRow(ServerLevel server, ItemResource resource) {
        if (resource == null || resource.isEmpty() || !MeMarketCatalog.ready(server, owner)
                || !ShopResearch.knowsMarket(server, owner, resource.toStack())) return null;
        return MeMarketCatalog.live(server.getServer(), resource);
    }

    long visibleAmount(ServerLevel server, MeMarketCatalog.Row row) {
        return row == null ? 0 : row.price().affordable(available(server), Long.MAX_VALUE);
    }

    Map<ItemResource, Long> availableStacks() {
        var server = activeLevel();
        return server == null ? Map.of() : view(server).stacks(server.getServer(), owner);
    }

    long aeExtract(ItemResource resource, long requested, boolean simulate) {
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

    private static void recordPaid(ServerLevel server, UUID payer, UUID receipt, ItemResource resource, long count) {
        // Item history is display only and currently bounded to int. The wallet always
        // uses exact long quantity * bundle price; history must not authorize delivery.
        try { ShopSaleHistory.record(server.getServer(), payer, receipt, resource.toStack(), (int)Math.min(Integer.MAX_VALUE, count)); }
        catch (RuntimeException unavailable) {
            com.mojang.logging.LogUtils.getLogger().warn("ME market item history unavailable for completed purchase {}", receipt, unavailable);
        }
    }

    private int extract(ServerLevel server, MeMarketCatalog.Row displayed, ItemResource resource, int amount,
                        TransactionContext transaction) {
        if (server == null || displayed == null || resource == null || !displayed.resource().equals(resource)
                || amount <= 0 || transaction == null) return 0;
        var live = liveRow(server, resource);
        if (live == null || !live.equals(displayed)) return 0;
        if (live.price().affordable(available(server), amount) == 0 || !writeAllowed(server, false)) return 0;
        // Validates the thread/depth of the transaction before reserving any money.
        journal.prepare(transaction);
        var mc = server.getServer();
        var payer = owner;
        String description = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(resource.toStack().getItem())
                + " " + server.dimension().identifier() + " " + worldPosition.toShortString();
        var hold = MeMarketWallet.reserve(mc, payer, live.price(), amount, description);
        if (hold == null) return 0;
        journal.add(new MeMarketJournal.Reserved(hold,
                () -> MeMarketWallet.finish(mc, hold, false),
                () -> {
                    // Once the extraction has been accepted, its exact price is frozen.
                    // Even removal or disabling during commit cannot make delivered goods free.
                    if (MeMarketWallet.finish(mc, hold, true))
                        recordPaid(server, payer, MeMarketWallet.purchaseReceipt(hold), resource, hold.count());
                }));
        return (int)hold.count();
    }

    private final class Port implements ResourceHandler<ItemResource> {
        @Override public int size() {
            var server = activeLevel();
            return server == null ? 0 : view(server).rows.size();
        }

        @Override public ItemResource getResource(int index) {
            var server = activeLevel();
            var row = server == null ? null : row(server, index);
            return row == null || visibleAmount(server, row) == 0 ? ItemResource.EMPTY : row.resource();
        }

        @Override public long getAmountAsLong(int index) {
            var server = activeLevel();
            return server == null ? 0 : visibleAmount(server, row(server, index));
        }

        @Override public boolean isValid(int index, ItemResource resource) { return false; }
        @Override public long getCapacityAsLong(int index, ItemResource resource) { return 0; }
        @Override public int insert(int index, ItemResource resource, int amount, TransactionContext transaction) { return 0; }
        @Override public int insert(ItemResource resource, int amount, TransactionContext transaction) { return 0; }

        @Override public int extract(int index, ItemResource resource, int amount, TransactionContext transaction) {
            var server = activeLevel();
            return server == null ? 0 : MeMarketInterfaceEntity.this.extract(server, row(server, index), resource, amount, transaction);
        }

        @Override public int extract(ItemResource resource, int amount, TransactionContext transaction) {
            var server = activeLevel();
            if (server == null || resource == null || resource.isEmpty()) return 0;
            return MeMarketInterfaceEntity.this.extract(server, view(server).index.get(resource), resource, amount, transaction);
        }
    }

    static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Item.BLOCK, CryptoEconomy.ME_MARKET_ENTITY.get(),
                (entity, side) -> entity.isRemoved() ? null : entity.port);
        MeMarketAeIntegration.register(event);
    }

    Object aeStorage(java.util.function.Supplier<Object> factory) {
        if (!triedAeStorage) { triedAeStorage = true; aeStorage = factory.get(); }
        return aeStorage;
    }

    @Override protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        var tag = new CompoundTag();
        if (owner != null) {
            PortNbt.putUuid(tag, "Owner", owner);
            if (!ownerName.isBlank()) tag.putString("OwnerName", ownerName);
        }
        tag.putBoolean("BuyEnabled", buyingEnabled);
        output.store(tag);
    }

    @Override protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        var tag = input.read(com.mojang.serialization.MapCodec.assumeMapUnsafe(CompoundTag.CODEC)).orElseGet(CompoundTag::new);
        owner = PortNbt.hasUuid(tag, "Owner") ? PortNbt.uuid(tag, "Owner") : null;
        String name = tag.getStringOr("OwnerName", "");
        ownerName = owner != null && name.matches("[A-Za-z0-9_]{1,16}") ? name : "";
        buyingEnabled = owner != null && tag.getBooleanOr("BuyEnabled", false);
    }
}

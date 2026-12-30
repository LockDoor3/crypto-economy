package com.sss.cryptoeconomy;

import com.sss.cryptoexchange.economy.MeMarketWallet;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;

/** Forge slot identity must never be reassigned to another item after a price/research change. */
final class MeMarketCatalog {
    private static final int OWNER_CACHE_LIMIT = 128;
    private static final Map<MinecraftServer, Table> TABLES = new WeakHashMap<>();
    private static final Map<MinecraftServer, java.util.LinkedHashMap<UUID, View>> OWNERS = new WeakHashMap<>();

    /** Exact canonical item, ordinary tags and Forge capabilities, never the offered count. */
    static final class Key {
        private final CompoundTag tag;
        private Key(CompoundTag tag) { this.tag = tag; }
        static Key of(ItemStack stack) {
            var nbt = stack.copyWithCount(1).serializeNBT();
            nbt.remove("Count");
            return new Key(nbt);
        }
        @Override public boolean equals(Object other) { return other instanceof Key key && tag.equals(key.tag); }
        @Override public int hashCode() { return tag.hashCode(); }
    }

    record Row(Key key, ItemStack stack, MeMarketWallet.Price price) {}
    record Available(ItemStack stack, long count) {}
    private record Table(long revision, boolean mining, List<Key> slots, List<Row> rows) {}

    static final class View {
        long tick;
        final long priceRevision, researchRevision;
        final boolean mining, ready;
        final java.lang.ref.WeakReference<ServerPlayer> online;
        final List<Key> slots;
        final List<Row> rows;
        final Map<Key, Row> index;
        private MeMarketWallet.Budget budget = new MeMarketWallet.Budget(-1, BigInteger.ZERO);
        private long teamBudgetRevision=-1;
        private UUID budgetFundingTeam;
        private List<Available> stacks = List.of();
        private BigInteger stacksCents;

        View(long tick, long priceRevision, long researchRevision, boolean mining, boolean ready,
             ServerPlayer online, List<Key> slots, List<Row> rows, Map<Key, Row> index) {
            this.tick = tick; this.priceRevision = priceRevision; this.researchRevision = researchRevision;
            this.mining = mining; this.ready = ready; this.online = new java.lang.ref.WeakReference<>(online);
            this.slots = slots; this.rows = rows; this.index = index;
        }

        Row row(int slot) { return slot < 0 || slot >= slots.size() ? null : index.get(slots.get(slot)); }

        BigInteger available(MinecraftServer server, UUID owner) {
            long revision = MeMarketWallet.revision(server);
            if (revision < 0) return BigInteger.ZERO;
            if(!com.sss.cryptoeconomy.teams.TeamData.effectiveAvailable(server))return BigInteger.ZERO;
            var team=com.sss.cryptoeconomy.teams.TeamData.effectiveTeam(server,owner);
            UUID funding=team!=null&&team.sharedBalance()?team.id():null;
            long teamRevision=team==null?0:com.sss.cryptoeconomy.teams.TeamData.researchRevision(server);
            if(budget.revision()!=revision||teamBudgetRevision!=teamRevision||!java.util.Objects.equals(budgetFundingTeam,funding)){
                budget=MeMarketWallet.budget(server,owner);
                teamBudgetRevision=teamRevision;
                budgetFundingTeam=funding;
            }
            return budget.cents();
        }

        List<Available> stacks(MinecraftServer server, UUID owner) {
            var cents = available(server, owner);
            if (MeMarketWallet.revision(server) < 0 || !ready || cents.signum() <= 0) return List.of();
            if (!cents.equals(stacksCents)) {
                var result = new ArrayList<Available>();
                for (var row : rows) {
                    long quantity = row.price().affordable(cents, Long.MAX_VALUE);
                    if (quantity > 0) result.add(new Available(row.stack().copy(), quantity));
                }
                stacks = List.copyOf(result);
                stacksCents = cents;
            }
            return stacks;
        }
    }

    static boolean ready(ServerLevel level, UUID owner) {
        var server = level.getServer();
        var online = server.getPlayerList().getPlayer(owner);
        if (online != null) return !ShopDeposit.hasPending(online) && ShopRecovery.ready(online);
        try {
            var journal = new ShopRecoveryJournal(WorldDataPaths.directory(server.getWorldPath(LevelResource.ROOT)), owner);
            var prior = journal.read();
            return prior == null || prior.phase() == ShopRecoveryJournal.Phase.COMMITTED
                    || prior.phase() == ShopRecoveryJournal.Phase.ABORTED;
        } catch (java.io.IOException | RuntimeException unavailable) {
            return false;
        }
    }

    static View view(ServerLevel level, UUID owner) {
        var server = level.getServer();
        long tick = server.getTickCount(), price = ShopMaterialPrice.revision(), research = ShopResearch.marketRevision();
        boolean mining = MiningPayoutSettings.enabled();
        var online = server.getPlayerList().getPlayer(owner);
        var owners = OWNERS.computeIfAbsent(server, unused -> new java.util.LinkedHashMap<>(16, .75f, true));
        var old = owners.get(owner);
        boolean same = old != null && old.priceRevision == price && old.researchRevision == research
                && old.mining == mining && old.online.get() == online;
        if (same && old.tick == tick) return old;
        boolean ready = ready(level, owner);
        if (same && old.ready == ready) { old.tick = tick; return old; }
        var visible = new ArrayList<Row>();
        var byKey = new HashMap<Key, Row>();
        var table = table(server);
        if (ready) for (var row : table.rows()) {
            if (ShopResearch.knowsMarket(level, owner, row.stack())) {
                visible.add(row); byKey.put(row.key(), row);
            }
        }
        var view = new View(tick, price, research, mining, ready, online, table.slots(), List.copyOf(visible), Map.copyOf(byKey));
        owners.put(owner, view);
        if (owners.size() > OWNER_CACHE_LIMIT) owners.remove(owners.keySet().iterator().next());
        return view;
    }

    private MeMarketCatalog() {}

    static Row live(MinecraftServer server, ItemStack input) {
        if (input == null || input.isEmpty() || input.is(CryptoEconomy.ME_MARKET_ITEM.get())
                || MiningEquipmentTrade.blocked(input)) return null;
        var offer = LaptopCatalog.marketOffer(server, input);
        if (offer == null || offer.stack().isEmpty() || !ShopPriceLimits.valid(offer.cents())) return null;
        var stack = offer.stack().copyWithCount(1);
        var key = Key.of(stack);
        return key.equals(Key.of(input)) ? new Row(key, stack, MeMarketWallet.Price.of(offer.cents(), offer.stack().getCount())) : null;
    }

    private static Table table(MinecraftServer server) {
        long revision = ShopMaterialPrice.revision();
        boolean mining = MiningPayoutSettings.enabled();
        Table prior = TABLES.get(server);
        if (prior != null && prior.revision() == revision && prior.mining() == mining) return prior;
        // Never compact/remove an index while any IItemHandler consumer may cache it.
        var slots = new java.util.LinkedHashSet<Key>();
        if (prior != null) slots.addAll(prior.slots());
        var result = new ArrayList<Row>();
        var seen = new java.util.HashSet<Key>();
        for (var offered : LaptopCatalog.snapshot(server)) {
            var row = live(server, offered.stack());
            if (row != null && seen.add(row.key())) {
                slots.add(row.key());
                result.add(row);
            }
        }
        var table = new Table(revision, mining, List.copyOf(slots), List.copyOf(result));
        TABLES.put(server, table);
        return table;
    }
}

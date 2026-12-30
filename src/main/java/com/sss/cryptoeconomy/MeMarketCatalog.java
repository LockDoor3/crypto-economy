package com.sss.cryptoeconomy;

import com.sss.cryptoexchange.economy.MeMarketWallet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;

/** Virtual variants and price are derived exclusively from the same server shop catalogue. */
final class MeMarketCatalog {
    private record Table(long revision, boolean mining, List<Row> rows) {}
    record Row(MeMarketKey resource, MeMarketWallet.Price price) {}
    private static final Map<MinecraftServer, Table> TABLES = new WeakHashMap<>();
    private static final int OWNER_CACHE_LIMIT = 128;
    private static final Map<MinecraftServer, java.util.LinkedHashMap<java.util.UUID, View>> OWNERS = new WeakHashMap<>();

    static final class View {
        long tick;
        final long priceRevision, researchRevision;
        final boolean mining, ready;
        final java.lang.ref.WeakReference<net.minecraft.server.level.ServerPlayer> online;
        final List<Row> rows;
        final Map<MeMarketKey, Row> index;
        private MeMarketWallet.Budget budget = new MeMarketWallet.Budget(-1, java.math.BigInteger.ZERO);
        private long teamBudgetRevision = -1;
        private java.util.UUID budgetFundingTeam;
        private Map<MeMarketKey, Long> stacks = Map.of();
        private java.math.BigInteger stacksCents;

        View(long tick, long priceRevision, long researchRevision, boolean mining, boolean ready,
             net.minecraft.server.level.ServerPlayer online, List<Row> rows, Map<MeMarketKey, Row> index) {
            this.tick = tick; this.priceRevision = priceRevision; this.researchRevision = researchRevision;
            this.mining = mining; this.ready = ready; this.online = new java.lang.ref.WeakReference<>(online); this.rows = rows; this.index = index;
        }

        java.math.BigInteger available(MinecraftServer server, java.util.UUID owner) {
            long revision = MeMarketWallet.revision(server);
            if (revision < 0) return java.math.BigInteger.ZERO;
            if(!com.sss.cryptoeconomy.teams.TeamData.effectiveAvailable(server))return java.math.BigInteger.ZERO;
            var team=com.sss.cryptoeconomy.teams.TeamData.effectiveTeam(server,owner);
            java.util.UUID funding=team!=null&&team.sharedBalance()?team.id():null;
            long teamRevision=team==null?0:com.sss.cryptoeconomy.teams.TeamData.researchRevision(server);
            if (budget.revision() != revision || teamBudgetRevision != teamRevision
                    ||!java.util.Objects.equals(budgetFundingTeam,funding)) {
                budget = MeMarketWallet.budget(server, owner);
                teamBudgetRevision=teamRevision;
                budgetFundingTeam=funding;
            }
            return budget.cents();
        }

        Map<MeMarketKey, Long> stacks(MinecraftServer server, java.util.UUID owner) {
            var cents = available(server, owner);
            long revision = MeMarketWallet.revision(server);
            if (revision < 0 || !ready || cents.signum() <= 0) return Map.of();
            if (!cents.equals(stacksCents)) {
                var result = new java.util.LinkedHashMap<MeMarketKey, Long>();
                for (var row : rows) {
                    long quantity = row.price().affordable(cents, Long.MAX_VALUE);
                    if (quantity > 0) result.put(row.resource(), quantity);
                }
                stacks = java.util.Collections.unmodifiableMap(result);
                stacksCents = cents;
            }
            return stacks;
        }
    }

    /** Validate the actual owner before a new purchase, including a disputed offline study. */
    static boolean ready(net.minecraft.server.level.ServerLevel level, java.util.UUID owner) {
        var server = level.getServer();
        var online = server.getPlayerList().getPlayer(owner);
        if (online != null) return !ShopDeposit.hasPending(online) && ShopRecovery.ready(online);
        try {
            var journal = new ShopRecoveryJournal(WorldDataPaths.directory(server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)), owner);
            var prior = journal.read();
            return prior == null || prior.phase() == ShopRecoveryJournal.Phase.COMMITTED
                    || prior.phase() == ShopRecoveryJournal.Phase.ABORTED;
        } catch (java.io.IOException | RuntimeException unavailable) {
            return false;
        }
    }

    /** One shared view per owner. Readiness is checked at most once per owner per tick
     * for previews, but real purchases repeat the check just before reserving/debiting. */
    static View view(net.minecraft.server.level.ServerLevel level, java.util.UUID owner) {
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
        var byResource = new HashMap<MeMarketKey, Row>();
        if (ready) for (var row : rows(server)) {
            if (ShopResearch.knowsMarket(level, owner, row.resource().toStack())) {
                visible.add(row); byResource.put(row.resource(), row);
            }
        }
        var view = new View(tick, price, research, mining, ready, online, List.copyOf(visible), Map.copyOf(byResource));
        owners.put(owner, view);
        if (owners.size() > OWNER_CACHE_LIMIT) owners.remove(owners.keySet().iterator().next());
        return view;
    }
    // The legacy IItemHandler extracts by slot index, not by ItemResource. Freeze
    // canonical indices for the registry lifetime; an item becoming unknown or unpriced
    // makes its slot empty instead of renumbering a cached external storage request.
    private static List<MeMarketKey> SLOT_KEYS;
    static List<MeMarketKey> slotKeys() {
        if (SLOT_KEYS != null) return SLOT_KEYS;
        var keys = new ArrayList<MeMarketKey>();
        var registry = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        registry.stream().sorted(java.util.Comparator.comparing(i -> registry.getKey(i).toString())).forEach(item -> {
            if (item == net.minecraft.world.item.Items.AIR) return;
            if (item == net.minecraft.world.item.Items.FIREWORK_ROCKET) {
                for (int flight=1;flight<=3;flight++) keys.add(MeMarketKey.of(FireworkPrices.rocket(flight)));
            } else keys.add(MeMarketKey.of(new ItemStack(item)));
        });
        return SLOT_KEYS=List.copyOf(keys);
    }

    private MeMarketCatalog() {}

    static Row live(MinecraftServer server, MeMarketKey resource) {
        if (resource == null || resource.isEmpty()) return null;
        ItemStack stack = resource.toStack();
        if (stack.is(CryptoEconomy.ME_MARKET_ITEM.get()) || MiningEquipmentTrade.blocked(stack)) return null;
        var offer = LaptopCatalog.marketOffer(server, stack);
        var row = convert(offer);
        return row != null && row.resource().equals(resource) ? row : null;
    }

    private static Row convert(LaptopCatalog.Offer offer) {
        if (offer == null || offer.stack().isEmpty() || !ShopPriceLimits.valid(offer.cents())) return null;
        return new Row(MeMarketKey.of(offer.stack().copyWithCount(1)),
                MeMarketWallet.Price.of(offer.cents(), offer.stack().getCount()));
    }

    static List<Row> rows(MinecraftServer server) {
        long revision = ShopMaterialPrice.revision();
        boolean mining = MiningPayoutSettings.enabled();
        Table table = TABLES.get(server);
        if (table != null && table.revision() == revision && table.mining() == mining) return table.rows();
        var result = new ArrayList<Row>();
        var seen = new java.util.HashSet<MeMarketKey>();
        for (var displayed : LaptopCatalog.snapshot(server)) {
            var row = live(server, MeMarketKey.of(displayed.stack()));
            if (row != null && seen.add(row.resource())) result.add(row);
        }
        var rows = List.copyOf(result);
        TABLES.put(server, new Table(revision, mining, rows));
        return rows;
    }
}

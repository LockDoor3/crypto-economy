package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.ShopMaterialPrice;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.Set;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.Items;

/** Server-only construction estimates in whole virtual-USDT cents. This class never debits accounts. */
public final class RealtyQuote {
    public static final long REPLACEMENT_CENTS = 10;
    public static final int NORMAL_BLOCKS_PER_SECOND = 2;
    public static final int FAST_BLOCKS_PER_SECOND = 50;
    private static final Comparator<BlockPos> POSITION_ORDER = Comparator.comparingInt((BlockPos p) -> p.getY())
            .thenComparingInt(p -> p.getZ()).thenComparingInt(p -> p.getX());

    private RealtyQuote() {}

    /** The site signature belongs to this single-player in-process quote, never to the wallet or a packet. */
    public record SiteCell(BlockPos pos, BlockState before, BlockState after) {}
    public record Quote(long materials, long labor, int blocks, List<String> unavailable,
                        long replacement, int cleared, List<SiteCell> confirmedSite, long orderFee, Set<String> stockBlocks) {
        public Quote(long materials, long labor, int blocks, List<String> unavailable) {
            this(materials, labor, blocks, unavailable, 0, 0, List.of(), 0, Set.of());
        }
        public Quote(long materials, long labor, int blocks, List<String> unavailable,
                     long replacement, int cleared, List<SiteCell> confirmedSite) {
            this(materials, labor, blocks, unavailable, replacement, cleared, confirmedSite, 0, Set.of());
        }
        public Quote(long materials, long labor, int blocks, List<String> unavailable,
                     long replacement, int cleared, List<SiteCell> confirmedSite, long orderFee) {
            this(materials,labor,blocks,unavailable,replacement,cleared,confirmedSite,orderFee,Set.of());
        }
        public Quote {
            if (materials < 0 || labor < 0 || blocks < 0 || replacement < 0 || cleared < 0 || cleared > blocks
                    || orderFee < 0 || (orderFee > 0 && (blocks == cleared || !unavailable.isEmpty())))
                throw new IllegalArgumentException("Invalid quote");
            Math.addExact(Math.addExact(Math.addExact(materials, labor), replacement), orderFee);
            unavailable = List.copyOf(unavailable);
            stockBlocks = Set.copyOf(stockBlocks);
            confirmedSite = confirmedSite instanceof RealtyLargePreflight.Cells ? confirmedSite : List.copyOf(confirmedSite);
        }
        int placementCount(){return blocks-cleared;}
        int replacedSolids(){
            if(confirmedSite instanceof RealtyLargePreflight.Cells packed)return packed.replacedSolids();
            int count=0;
            for(var cell:confirmedSite)if(!cell.before().isAir()&&!cell.after().isAir())count++;
            return count;
        }
        public long baseTotal() { return Math.addExact(Math.addExact(materials, labor), replacement); }
        public long total() { return Math.addExact(baseTotal(), orderFee); }
    }

    /** Preview the separately held fee. Air-only clearing and unavailable work never reserve it. */
    static Quote withOrderFee(Quote base) {
        if (base.orderFee() != 0 || base.blocks() <= base.cleared() || !base.unavailable().isEmpty()) return base;
        try {
            return new Quote(base.materials(), base.labor(), base.blocks(), base.unavailable(), base.replacement(),
                    base.cleared(), base.confirmedSite(), com.sss.cryptoexchange.economy.RealtyWallet.ORDER_FEE_CENTS, base.stockBlocks());
        } catch (ArithmeticException tooLarge) {
            return new Quote(base.materials(), base.labor(), base.blocks(), List.of("crypto_economy:amount_overflow"),
                    base.replacement(), base.cleared(), base.confirmedSite());
        }
    }

    static Quote withConfirmedSite(Quote quote, List<SiteCell> site) {
        return new Quote(quote.materials(), quote.labor(), quote.blocks(), quote.unavailable(), quote.replacement(),
                quote.cleared(), site, quote.orderFee(), quote.stockBlocks());
    }

    /** No new material or placement labor for clearing; already-air and already-matching cells are absent. */
    static Quote fullQuote(Quote materialsAndLabor, int cleared, int replaced, List<SiteCell> changedSite) {
        long fee = Math.multiplyExact((long)replaced, REPLACEMENT_CENTS);
        int operations = Math.addExact(materialsAndLabor.blocks(), cleared);
        try {
            return new Quote(materialsAndLabor.materials(), materialsAndLabor.labor(), operations,
                    materialsAndLabor.unavailable(), fee, cleared, changedSite, 0, materialsAndLabor.stockBlocks());
        } catch (ArithmeticException tooLarge) {
            return new Quote(0, 0, operations, List.of("crypto_economy:amount_overflow"), fee, cleared, changedSite);
        }
    }

    /** Frozen costs include both materials and labor for refunding only unplaced cells. */
    public record PricedQuote(Quote quote, Map<BlockPos, Long> cellCents) {
        public PricedQuote {
            cellCents = Map.copyOf(cellCents);
        }
    }

    private static final class MaterialCount {
        private final List<BlockPos> positions = new ArrayList<>();
        private final TreeSet<String> blockIds = new TreeSet<>();
        private int count;
        private boolean inventorySafe = true;
        private BigInteger cost;
    }

    static Quote calculate(ServerPlayer player, List<LitematicReader.Cell> cells, long laborRate) {
        var server = player.serverLevel().getServer();
        return calculateQuote(cells, laborRate, (item, count) -> ShopMaterialPrice.realtyCents(server, item, count));
    }

    static Quote calculateQuote(List<LitematicReader.Cell> cells, long laborRate, BiFunction<Item, Integer, BigInteger> price) {
        return price(cells, laborRate, price, false, false).quote();
    }

    static Quote calculateForBuild(ServerPlayer player, List<LitematicReader.Cell> cells, long laborRate) {
        var server = player.serverLevel().getServer();
        return price(cells, laborRate, (item,count)->ShopMaterialPrice.realtyCents(server,item,count), false, true).quote();
    }

    private static boolean looseFluid(BlockState state) {
        return state.is(Blocks.WATER) || state.is(Blocks.LAVA);
    }

    static boolean flowingLooseFluid(BlockState state){
        return looseFluid(state)&&state.getValue(net.minecraft.world.level.block.LiquidBlock.LEVEL)!=0;
    }

    static boolean lavaSource(BlockState state){
        return state.is(Blocks.LAVA)&&state.getValue(net.minecraft.world.level.block.LiquidBlock.LEVEL)==0;
    }

    /** A construction cell buys the contents, not a bucket. Missing/inverted quotes never subsidise an order. */
    static BigInteger lavaUnit(BiFunction<Item,Integer,BigInteger> price){
        return bucketContentUnit(price,Items.LAVA_BUCKET);
    }

    static BigInteger bucketContentUnit(BiFunction<Item,Integer,BigInteger> price,Item filledBucket){
        var filled=price.apply(filledBucket,1);
        var empty=price.apply(Items.BUCKET,1);
        return filled==null||empty==null||filled.signum()<=0||empty.signum()<=0||filled.compareTo(empty)<0
                ?null:filled.subtract(empty);
    }

    /** Old plans could charge one cent on waterlogged inventory materials. Keep their signed costs untouched. */
    static boolean validFrozenStockCharge(BlockState state,long extra){
        return extra==0||extra==1&&state.getFluidState().is(FluidTags.WATER);
    }

    record MaterialEstimate(BigInteger knownCents, boolean complete) {}

    /** Store quantities, never prices, for file thumbnails and multiplayer card estimates. */
    record MaterialBill(Map<Item, Integer> items, int lavaCells, boolean hasItemlessBlock, Map<BlockState, Integer> special) {
        MaterialBill {
            items=Map.copyOf(items);special=Map.copyOf(special);
            if(lavaCells<0)throw new IllegalArgumentException("Invalid lava count");
        }

        MaterialEstimate estimate(BiFunction<Item, Integer, BigInteger> price) {
            var lava=lavaCells==0?BigInteger.ZERO:lavaUnit(price);
            var known=lava==null?BigInteger.ZERO:lava.multiply(BigInteger.valueOf(lavaCells));
            boolean complete=!hasItemlessBlock&&lava!=null;
            for (var entry : items.entrySet()) {
                var cost = price.apply(entry.getKey(), entry.getValue());
                if (cost == null) complete = false;
                else known = known.add(cost);
            }
            for (var entry : special.entrySet()) {
                var cost = RealtyBlockMaterial.of(entry.getKey()).price(price, entry.getValue());
                if (cost == null) complete = false;
                else known = known.add(cost);
            }
            return new MaterialEstimate(known, complete);
        }
    }

    static MaterialBill catalogMaterials(LitematicReader.Blueprint blueprint) {
        // The reader has already resolved equal overlaps and separated explicit air.
        if (blueprint.cells().size() > LitematicReader.MAX_CELL_SLOTS) return null;
        var items = new HashMap<Item, Integer>();
        var special = new HashMap<BlockState, Integer>();
        int[] lavaCells = { 0 };
        boolean[] itemless = { false };
        blueprint.visitMaterialCounts((state, count) -> {
            if (state.isAir()) return;
            if (lavaSource(state)) { lavaCells[0]=Math.addExact(lavaCells[0],count); return; }
            if (looseFluid(state)) return;
            var material = RealtyBlockMaterial.of(state);
            if (material == null) itemless[0] = true;
            else if (material.special()) special.merge(state.getBlock().defaultBlockState(), count, Integer::sum);
            else items.merge(material.first(), Math.multiplyExact(count, RealtyBlockMaterial.units(state)), Math::addExact);
        });
        return new MaterialBill(items,lavaCells[0],itemless[0],special);
    }

    /** The caller supplies only cells it intends to place and the rate already bound to the full original. */
    static PricedQuote calculateDetailed(ServerPlayer player, List<LitematicReader.Cell> cells, long laborRate) {
        var server = player.serverLevel().getServer();
        return price(cells, laborRate, (item, count) -> ShopMaterialPrice.realtyCents(server, item, count), true, true);
    }

    static PricedQuote calculateDetailed(List<LitematicReader.Cell> cells, long laborRate,
                                         BiFunction<Item, Integer, BigInteger> price) {
        return price(cells, laborRate, price, true, false);
    }

    static PricedQuote calculateInventoryDetailed(List<LitematicReader.Cell> cells, long laborRate,
            BiFunction<Item, Integer, BigInteger> prices) {
        return price(cells,laborRate,prices,true,true);
    }

    private static PricedQuote price(List<LitematicReader.Cell> cells, long laborRate,
                                     BiFunction<Item, Integer, BigInteger> price, boolean freezeCells, boolean inventoryAllowed) {
        if (laborRate < 0) throw new IllegalArgumentException("Invalid placement labor rate");
        var unavailable = new TreeSet<String>();
        Map<BlockPos, BlockState> uniqueCells = new HashMap<>();
        Map<BlockPos, Long> cellCosts = freezeCells ? new HashMap<>() : Map.of();
        Map<RealtyBlockMaterial, MaterialCount> items = new HashMap<>();
        int lavaCells = 0;

        for (var cell : cells) {
            BlockState state = cell.state();
            if (state.isAir()) continue;
            BlockPos pos = cell.pos().immutable();
            BlockState previous = uniqueCells.putIfAbsent(pos, state);
            if (previous != null) {
                if (!previous.equals(state)) unavailable.add("crypto_economy:overlapping_cells");
                continue;
            }

            // Waterlogged states contain water, but still correspond to a single placement action.
            if (lavaSource(state)) lavaCells++;
            if (freezeCells) cellCosts.put(pos,laborRate);
            if (looseFluid(state)) continue;

            var item = RealtyBlockMaterial.of(state);
            String blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            if (item == null) {
                unavailable.add(blockId);
                continue;
            }
            var material = items.computeIfAbsent(item, unused -> new MaterialCount());
            int units = RealtyBlockMaterial.units(state);
            material.count = Math.addExact(material.count, units);
            material.inventorySafe &= RealtyInventoryMaterials.item(state) == item.first();
            if (freezeCells) material.positions.add(pos);
            material.blockIds.add(blockId);
        }

        var stock = new TreeSet<String>();
        int blocks = uniqueCells.size();
        long labor = Math.multiplyExact((long) blocks, laborRate);
        var lava= lavaCells==0?BigInteger.ZERO:lavaUnit(price);
        if(lava==null)unavailable.add("minecraft:lava");
        BigInteger materialCents=lava==null?BigInteger.ZERO:lava.multiply(BigInteger.valueOf(lavaCells));
        for (var entry : items.entrySet()) {
            var material = entry.getValue();
            material.cost = entry.getKey().price(price, material.count);
            if (material.cost == null && inventoryAllowed && material.inventorySafe && !entry.getKey().special()
                    && RealtyInventoryMaterials.accepts(material.blockIds,entry.getKey().first())) {
                material.cost = BigInteger.ZERO;
                stock.addAll(material.blockIds);
            }
            if (material.cost == null) unavailable.addAll(material.blockIds);
            else materialCents = materialCents.add(material.cost);
        }
        if (materialCents.compareTo(BigInteger.valueOf(Long.MAX_VALUE - labor)) > 0) {
            unavailable.add("crypto_economy:amount_overflow");
            return new PricedQuote(new Quote(0, labor, blocks, List.copyOf(unavailable)), Map.of());
        }

        Quote quote = new Quote(materialCents.longValueExact(), labor, blocks, List.copyOf(unavailable), 0, 0, List.of(), 0, stock);
        if (!freezeCells || !unavailable.isEmpty()) return new PricedQuote(quote, Map.of());

        if(lavaCells!=0&&lava.signum()!=0){
            long frozen=Math.addExact(laborRate,lava.longValueExact());
            uniqueCells.forEach((pos,state)->{if(lavaSource(state))cellCosts.put(pos,frozen);});
        }
        for (var material : items.values()) {
            // Some whole bundles contain fractional per-cell cents. Give any remainder to the
            // first positions in a stable order so every quoted cent is allocated once.
            material.positions.sort(POSITION_ORDER);
            long cost = material.cost.longValueExact();
            long whole = cost / material.count, remainder = cost % material.count;
            for (BlockPos pos : material.positions) {
                int units = RealtyBlockMaterial.units(uniqueCells.get(pos));
                long extra = Math.min(remainder, units);
                remainder -= extra;
                cellCosts.put(pos, Math.addExact(cellCosts.get(pos), Math.addExact(Math.multiplyExact(whole, units), extra)));
            }
        }
        return new PricedQuote(quote, cellCosts);
    }
}

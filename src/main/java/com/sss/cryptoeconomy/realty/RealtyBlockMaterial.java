package com.sss.cryptoeconomy.realty;

import java.math.BigInteger;
import java.util.Set;
import java.util.function.BiFunction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.FlowerBedBlock;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.TurtleEggBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.BlockState;

/** Material rules for schematic blocks only; never registers or prices new shop articles. */
record RealtyBlockMaterial(Item first, Item second, Long fixedCents) {
    // Historical reference conversion: seven gold ingots at 2,048 EMC, 1 EMC = 1 virtual USDT cent.
    private static final RealtyBlockMaterial BELL = new RealtyBlockMaterial(Items.BELL, null, 14_336L);
    // Construction ignition costs one cent per flame; the researched tool is not consumed or sold as fire.
    private static final RealtyBlockMaterial FIRE = new RealtyBlockMaterial(Items.FLINT_AND_STEEL, null, 1L);
    private static final RealtyBlockMaterial POWDER_SNOW = new RealtyBlockMaterial(Items.POWDER_SNOW_BUCKET, null, null);

    static RealtyBlockMaterial of(BlockState state) {
        if (state.isAir() || state.is(Blocks.WATER) || state.is(Blocks.LAVA)) return null;
        if (state.is(Blocks.BELL)) return BELL;
        if (RealtyFirePlacement.fire(state)) return FIRE;
        if (state.is(Blocks.POWDER_SNOW)) return POWDER_SNOW;
        // The native body block and the top both drop exactly one kelp item.
        // Price every cell; inventory fallback remains restricted to exact BlockItems.
        if (state.is(Blocks.KELP_PLANT)) return new RealtyBlockMaterial(Items.KELP,null,null);
        if (state.getBlock() instanceof FlowerPotBlock pot && !state.is(Blocks.FLOWER_POT)) {
            Item content = pot.getPotted().asItem();
            return content == Items.AIR ? null : new RealtyBlockMaterial(Items.FLOWER_POT, content, null);
        }
        Item item = state.getBlock().asItem();
        return item == Items.AIR ? null : new RealtyBlockMaterial(item, null, null);
    }

    /** Item quantity, not operations. Only count states where stacking one more item increases this property. */
    static int units(BlockState state) {
        var block = state.getBlock();
        if (block instanceof SlabBlock && state.hasProperty(SlabBlock.TYPE))
            return state.getValue(SlabBlock.TYPE) == SlabType.DOUBLE ? 2 : 1;
        if (block instanceof CandleBlock && state.hasProperty(CandleBlock.CANDLES)) return state.getValue(CandleBlock.CANDLES);
        if (block instanceof SeaPickleBlock && state.hasProperty(SeaPickleBlock.PICKLES)) return state.getValue(SeaPickleBlock.PICKLES);
        if (block instanceof TurtleEggBlock && state.hasProperty(TurtleEggBlock.EGGS)) return state.getValue(TurtleEggBlock.EGGS);
        if (block instanceof FlowerBedBlock && state.hasProperty(FlowerBedBlock.AMOUNT)) return state.getValue(FlowerBedBlock.AMOUNT);
        if (block instanceof SnowLayerBlock && state.hasProperty(SnowLayerBlock.LAYERS)) return state.getValue(SnowLayerBlock.LAYERS);
        return 1;
    }

    boolean bucketContents() { return first == Items.POWDER_SNOW_BUCKET; }

    boolean special() { return second != null || fixedCents != null || bucketContents(); }

    BigInteger price(BiFunction<Item, Integer, BigInteger> prices, int count) {
        if (bucketContents()) {
            var unit = RealtyQuote.bucketContentUnit(prices, first);
            return unit == null ? null : unit.multiply(BigInteger.valueOf(count));
        }
        if (equals(FIRE)) return BigInteger.valueOf(fixedCents).multiply(BigInteger.valueOf(count));
        var base = prices.apply(first, count);
        if (fixedCents != null)
            return base != null ? base : BigInteger.valueOf(fixedCents).multiply(BigInteger.valueOf(count));
        if (base == null || second == null) return base;
        var extra = prices.apply(second, count);
        return extra == null ? null : base.add(extra);
    }

    void addResearchItems(Set<Item> items) {
        // Construction buys only loose snow, never the filled container (same as water/lava).
        if (bucketContents()) return;
        if (first != null) items.add(first);
        if (second != null) items.add(second);
    }
}

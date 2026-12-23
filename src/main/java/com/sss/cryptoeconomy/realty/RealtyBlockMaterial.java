package com.sss.cryptoeconomy.realty;

import java.math.BigInteger;
import java.util.Set;
import java.util.function.BiFunction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.PinkPetalsBlock;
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

    static RealtyBlockMaterial of(BlockState state) {
        if (state.isAir() || state.is(Blocks.WATER) || state.is(Blocks.LAVA)) return null;
        if (state.is(Blocks.BELL)) return BELL;
        if (state.getBlock() instanceof FlowerPotBlock pot && !state.is(Blocks.FLOWER_POT)) {
            Item content = pot.getContent().asItem();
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
        if (block instanceof PinkPetalsBlock && state.hasProperty(PinkPetalsBlock.AMOUNT)) return state.getValue(PinkPetalsBlock.AMOUNT);
        if (block instanceof SnowLayerBlock && state.hasProperty(SnowLayerBlock.LAYERS)) return state.getValue(SnowLayerBlock.LAYERS);
        return 1;
    }

    boolean special() { return second != null || fixedCents != null; }

    BigInteger price(BiFunction<Item, Integer, BigInteger> prices, int count) {
        var base = prices.apply(first, count);
        if (fixedCents != null)
            return base != null ? base : BigInteger.valueOf(fixedCents).multiply(BigInteger.valueOf(count));
        if (base == null || second == null) return base;
        var extra = prices.apply(second, count);
        return extra == null ? null : base.add(extra);
    }

    void addResearchItems(Set<Item> items) {
        if (first != null) items.add(first);
        if (second != null) items.add(second);
    }
}

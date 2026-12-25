package com.sss.cryptoeconomy.realty;

import java.math.BigInteger;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Material details for large grids: the importer already computed immutable per-state counts. */
final class RealtyPaletteRows {
    private RealtyPaletteRows() {}
    static final class Group {
        final BlockState state;
        int count, units;
        final java.util.Set<String> concreteBlockIds=new java.util.HashSet<>();
        boolean inventorySafe=true;
        Group(BlockState state){this.state=state;}
        Long price(BiFunction<Item,Integer,BigInteger> unit){
            if (state.is(Blocks.WATER))return 0L;
            if (state.is(Blocks.LAVA)){
                var lava=RealtyQuote.lavaUnit(unit);
                if(lava==null)return null;
                try{return lava.multiply(BigInteger.valueOf(count)).longValueExact();}
                catch(ArithmeticException overflow){return null;}
            }
            var material=RealtyBlockMaterial.of(state);
            if(material==null)return null;
            var amount=material.price(unit,units);
            if(amount==null)return null;
            try{return amount.longValueExact();}
            catch(ArithmeticException overflow){return null;}
        }
    }
    static Map<ResourceLocation,Group> summarize(LitematicReader.Blueprint source) {
        var groups=new HashMap<ResourceLocation,Group>();
        source.visitMaterialCounts((state,count)->{
            if(state.isAir()||RealtyQuote.flowingLooseFluid(state))return;
            var id=RealtyMaterialIdentity.groupId(state);
            var group=groups.computeIfAbsent(id,k->new Group(state));
            group.concreteBlockIds.add(RealtyMaterialIdentity.blockId(state).toString());
            group.inventorySafe&=RealtyInventoryMaterials.item(state)!=null;
            group.count=Math.addExact(group.count,count);
            group.units=Math.addExact(group.units,Math.multiplyExact(count, RealtyBlockMaterial.units(state)));
        });
        return groups;
    }
}

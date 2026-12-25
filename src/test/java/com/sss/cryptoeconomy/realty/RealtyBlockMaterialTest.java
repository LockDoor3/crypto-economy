package com.sss.cryptoeconomy.realty;

import java.math.BigInteger;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

public final class RealtyBlockMaterialTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var cells=List.of(cell(1,Blocks.POTTED_DEAD_BUSH),cell(2,Blocks.POTTED_BLUE_ORCHID),
                cell(3,Blocks.POTTED_BLUE_ORCHID),cell(5,Blocks.BELL));
        BiFunction<Item,Integer,BigInteger> rates=(item,n)->{
            if(item==Items.FLOWER_POT)return BigInteger.valueOf(48L*n);
            if(item==Items.DEAD_BUSH)return BigInteger.valueOf(n);
            if(item==Items.BLUE_ORCHID)return BigInteger.valueOf(16L*n);
            if(item==Items.BELL)return null;
            throw new AssertionError("Unexpected shop lookup: "+item);
        };
        var detail=RealtyQuote.calculateDetailed(cells,100,rates);
        var blueprint=new LitematicReader.Blueprint("Special blocks",cells);
        check(detail.quote().unavailable().isEmpty() && detail.quote().materials()==14513
                && detail.quote().labor()==400,"ordinary quote material/labor split");
        check(detail.cellCents().get(cells.get(0).pos())==149, "allocated pot price");
        var single = Blocks.OAK_SLAB.defaultBlockState();
        var doubled = single.setValue(net.minecraft.world.level.block.SlabBlock.TYPE,net.minecraft.world.level.block.state.properties.SlabType.DOUBLE);
        var slabCells=List.of(new LitematicReader.Cell(new BlockPos(0,64,0),doubled),
                new LitematicReader.Cell(new BlockPos(1,64,0),single));
        var slabBp=new LitematicReader.Blueprint("Two slab states",slabCells);
        // A bundled offer includes rounding: three slab items cost 11 cents total, not a sum of two rounded offers.
        BiFunction<Item,Integer,BigInteger> slabPrice=(i,n)->i==Items.OAK_SLAB?BigInteger.valueOf((10L*n+2)/3+n%2):null;
        var slabQuote=RealtyQuote.calculateDetailed(slabCells,500,slabPrice);
        check(slabQuote.quote().materials()==11&&slabQuote.quote().labor()==1000&&slabQuote.quote().blocks()==2,"three slab items and two placements");
        check(slabQuote.cellCents().get(slabCells.get(0).pos())==508&&slabQuote.cellCents().get(slabCells.get(1).pos())==503,"double slab receives two material units, including rounding cents");
        check(RealtyQuote.catalogMaterials(slabBp).estimate(slabPrice).knownCents().longValueExact()==11,"catalog shares mixed slab quantities");
        var slabGroup=RealtyPaletteRows.summarize(slabBp).values().iterator().next();
        check(slabGroup.count==2&&slabGroup.units==3&&slabGroup.price(slabPrice)==11,"large palette separates item count and placement count");
        var noPrice=RealtyQuote.calculateInventoryDetailed(slabCells,500,(i,n)->null).quote();
        check(noPrice.unavailable().isEmpty()&&noPrice.stockBlocks().equals(Set.of("minecraft:oak_slab"))
                &&RealtyInventoryMaterials.item(doubled)==Items.OAK_SLAB&&RealtyInventoryMaterials.item(single)==Items.OAK_SLAB,
                "mixed single and double unpriced slabs use the player wallet");
        testStackedMaterials();
        testAquaticMaterials();
        var head = cell(4, Blocks.PISTON_HEAD);
        var heads = List.of(head);
        var headBlueprint = new LitematicReader.Blueprint("Unpriced technical block", heads);
        check(RealtyBlockMaterial.of(head.state()) == null, "piston head must not have a default material price");
        check(RealtyQuote.calculateQuote(heads,100,rates).unavailable().equals(List.of("minecraft:piston_head")),
                "piston head reports no price rather than a free material");
        check(!RealtyQuote.catalogMaterials(headBlueprint).estimate(rates).complete(), "catalog omits a price for the head");
        check(RealtyPaletteRows.summarize(headBlueprint).values().iterator().next().price(rates) == null,
                "palette does not show a zero price for the head");
        var catalog=RealtyQuote.catalogMaterials(blueprint).estimate(rates);
        check(catalog.complete()&&catalog.knownCents().longValueExact()==detail.quote().materials(),"hover quote consistency");
        var rows=RealtyPaletteRows.summarize(blueprint);
        for(var g:rows.values())check(g.price(rates)!=null,"known row: "+g.state);
        check(rows.values().stream().mapToLong(g->g.price(rates)).sum()==detail.quote().materials(),"large material rows");
        check(RealtyBuild.researchItems(cells).equals(Set.of(Items.FLOWER_POT,Items.DEAD_BUSH,Items.BLUE_ORCHID,Items.BELL)),
                "existing components, never a new study target");
        var missing=RealtyQuote.calculateQuote(cells,100,(item,n)->item==Items.BLUE_ORCHID?null:rates.apply(item,n));
        check(missing.unavailable().equals(List.of("minecraft:potted_blue_orchid")),"missing component diagnostic");
        for (var b : List.of(Blocks.WALL_TORCH,Blocks.OAK_WALL_HANGING_SIGN,Blocks.REDSTONE_WIRE,Blocks.TRIPWIRE,
                Blocks.ATTACHED_PUMPKIN_STEM,Blocks.ATTACHED_MELON_STEM,Blocks.CARROTS,Blocks.POTATOES,Blocks.WHEAT,
                Blocks.KELP_PLANT,Blocks.TALL_SEAGRASS,Blocks.PISTON_HEAD,Blocks.MOVING_PISTON)) {
            var m=RealtyBlockMaterial.of(b.defaultBlockState());
            System.out.println(BuiltInRegistries.BLOCK.getKey(b)+" => "+(m==null?"NO_ITEM":m.first()==null?"ZERO":BuiltInRegistries.ITEM.getKey(m.first()))
                    +" safe="+RealtyBuild.safeOutput(b.defaultBlockState()));
        }
        System.out.println("Special block pricing agrees for quote, frozen cell costs, catalog and palette rows.");
    }
    private static void testAquaticMaterials(){
        var bottom=cell(30,Blocks.KELP_PLANT);
        var top=cell(31,Blocks.KELP);
        var cells=List.of(bottom,top);
        var bp=new LitematicReader.Blueprint("Kelp",cells);
        check(RealtyBlockMaterial.of(bottom.state()).equals(RealtyBlockMaterial.of(top.state()))
                &&RealtyBlockMaterial.of(bottom.state()).first()==Items.KELP,"native kelp body maps to its actual drop");
        var rates=(BiFunction<Item,Integer,BigInteger>)(item,n)->item==Items.KELP?BigInteger.valueOf(n):null;
        var quote=RealtyQuote.calculateDetailed(cells,100,rates);
        check(quote.quote().materials()==2&&quote.quote().unavailable().isEmpty()
                &&quote.cellCents().get(bottom.pos())==101&&quote.cellCents().get(top.pos())==101,
                "one item per kelp cell, no free body and consistent frozen charges");
        var id=BuiltInRegistries.BLOCK.getKey(Blocks.KELP);
        var groups=RealtyPaletteRows.summarize(bp);var row=groups.get(id);
        check(groups.size()==1&&row!=null&&row.units==2&&row.count==2&&row.price(rates)==2
                &&row.concreteBlockIds.size()==2,"kelp palette groups top/body without losing concrete blocks");
        check(RealtyQuote.catalogMaterials(bp).estimate(rates).complete()
                &&RealtyQuote.catalogMaterials(bp).estimate(rates).knownCents().equals(BigInteger.TWO),
                "catalog price agrees with detailed and packed paths");
        check(bp.visibleSolids(Set.of(id),()->true).cells().isEmpty(),
                "grouped kelp filter hides both physical placements");
        check(RealtyMaterialIdentity.groupId(Blocks.WALL_TORCH.defaultBlockState()).equals(
                   RealtyMaterialIdentity.groupId(Blocks.TORCH.defaultBlockState())),
                "standing and wall variants share one native material row");
        var stock=RealtyQuote.calculateInventoryDetailed(cells,100,(item,n)->null).quote();
        check(stock.stockBlocks().isEmpty()&&stock.unavailable().containsAll(Set.of("minecraft:kelp","minecraft:kelp_plant")),
                "unpriced plant body does not gain a new inventory placement permission");
        check(RealtyBlockMaterial.of(Blocks.TALL_SEAGRASS.defaultBlockState())==null,
                "unvalidated individual tall-seagrass half is not silently made a paid one-item placement");
        var powder=cell(32,Blocks.POWDER_SNOW);
        var snowRates=(BiFunction<Item,Integer,BigInteger>)(item,n)->item==Items.BUCKET?BigInteger.valueOf(768L*n):
                item==Items.POWDER_SNOW_BUCKET?BigInteger.valueOf(772L*n):null;
        check(RealtyBlockMaterial.of(powder.state()).bucketContents()
                &&RealtyQuote.calculateDetailed(List.of(powder),100,snowRates).quote().materials()==4
                &&RealtyQuote.catalogMaterials(new LitematicReader.Blueprint("Snow",List.of(powder))).estimate(snowRates)
                   .knownCents().equals(BigInteger.valueOf(4))
                &&RealtyBuild.researchItems(List.of(powder)).isEmpty(),
                "powder snow quotes only contents and does not require filled-bucket research");
        check(RealtyQuote.calculateInventoryDetailed(List.of(powder),100,(i,n)->null).quote().unavailable().contains("minecraft:powder_snow"),
                "missing container quote does not create free or inventory-supplied powder snow");
    }
    private static void testStackedMaterials(){
        var candles=Blocks.RED_CANDLE.defaultBlockState();
        var four=candles.setValue(net.minecraft.world.level.block.CandleBlock.CANDLES,4);
        var cells=List.of(new LitematicReader.Cell(new BlockPos(0,64,0),four),
                new LitematicReader.Cell(new BlockPos(1,64,0),candles));
        var blueprint=new LitematicReader.Blueprint("Grouped candles",cells);
        BiFunction<Item,Integer,BigInteger> price=(i,n)->i==Items.RED_CANDLE?BigInteger.valueOf((3L*n+1)/2):null;
        var quote=RealtyQuote.calculateDetailed(cells,100,price);
        check(quote.quote().materials()==8 && quote.quote().labor()==200 && quote.quote().blocks()==2,"five candle items, two placements");
        check(quote.cellCents().get(cells.get(0).pos())==107 && quote.cellCents().get(cells.get(1).pos())==101,"exact partial-cell refund allocation");
        check(RealtyQuote.catalogMaterials(blueprint).estimate(price).knownCents().longValueExact()==8,"catalog matches final candle charge");
        var group=RealtyPaletteRows.summarize(blueprint).values().iterator().next();
        check(group.count==2 && group.units==5 && group.price(price)==8,"large palette matches final candle charge");
        check(RealtyQuote.calculateInventoryDetailed(cells,100,(i,n)->null).quote().stockBlocks().equals(Set.of("minecraft:red_candle"))
                && RealtyInventoryMaterials.item(four)==Items.RED_CANDLE,"ordinary stacked candles qualify for exact inventory supply");
        check(RealtyBlockMaterial.units(Blocks.SEA_PICKLE.defaultBlockState().setValue(net.minecraft.world.level.block.SeaPickleBlock.PICKLES,3))==3,"three pickles");
        check(RealtyBlockMaterial.units(Blocks.TURTLE_EGG.defaultBlockState().setValue(net.minecraft.world.level.block.TurtleEggBlock.EGGS,4))==4,"four eggs");
        check(RealtyBlockMaterial.units(Blocks.PINK_PETALS.defaultBlockState().setValue(net.minecraft.world.level.block.PinkPetalsBlock.AMOUNT,3))==3,"three petals");
        check(RealtyBlockMaterial.units(Blocks.SNOW.defaultBlockState().setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS,8))==8,"eight layers");
        check(RealtyBlockMaterial.units(Blocks.REDSTONE_WIRE.defaultBlockState().setValue(net.minecraft.world.level.block.RedStoneWireBlock.POWER,15))==1,"power is not an item count");

        // Large plans freeze in build order, which can differ from Y/Z/X. Cover every remainder for mixed counts.
        int[] units={1,4,8,2}; int total=java.util.Arrays.stream(units).sum();
        for(int remainder=0;remainder<total;remainder++){
            var allocation=new RealtyLargePreflight.Material(RealtyBlockMaterial.of(four));
            allocation.remainder=remainder;int[] expected=new int[units.length];int left=remainder;
            for(int i=0;i<units.length;i++){
                expected[i]=Math.min(left,units[i]);left-=expected[i];
                allocation.allocateExtra(i*3+1,units[i]);
            }
            int sum=0;
            for(int i=units.length-1;i>=0;i--){
                int cents=allocation.extraAt(i*3+1,units[i]);sum+=cents;
                check(cents==expected[i],"large-plan charged/refundable cents by cell");
            }
            check(sum==remainder&&allocation.remainder==0,"large-plan total preserved");
        }
    }
    private static LitematicReader.Cell cell(int x,Block b){return new LitematicReader.Cell(new BlockPos(x,64,0),b.defaultBlockState());}
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
}

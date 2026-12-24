package com.sss.cryptoeconomy.realty;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.BiFunction;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Contents-only pricing must stay identical in the ordinary, palette and frozen quote paths. */
public final class RealtyPowderSnowQuoteTest {
    static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var state=Blocks.POWDER_SNOW.defaultBlockState();
        var material=RealtyBlockMaterial.of(state);
        check(material!=null&&material.bucketContents()&&material.special()&&material.first()==Items.POWDER_SNOW_BUCKET,"powder snow maps to contents-only bucket");
        check(RealtyPlacementData.materialItem(state)==Items.POWDER_SNOW_BUCKET,"material icon");
        check(RealtyInventoryMaterials.item(state)==null,"no inventory container consumption");
        check(RealtyBuild.researchItems(List.of(new LitematicReader.Cell(BlockPos.ZERO,state))).isEmpty(),"no bucket study requirement for loose snow");
        check(RealtyBuild.safeOutput(state),"native powder snow may be placed");
        for(long bucket:new long[]{1,768,2000,Long.MAX_VALUE-4}){
            BiFunction<Item,Integer,BigInteger> prices=(item,count)->{
                long cents=item==Items.BUCKET?bucket:item==Items.POWDER_SNOW_BUCKET?bucket+4:-1;
                return cents<0?null:BigInteger.valueOf(cents).multiply(BigInteger.valueOf(count));
            };
            for(int count:new int[]{1,3,200}){
                var cells=new ArrayList<LitematicReader.Cell>();
                for(int i=0;i<count;i++)cells.add(new LitematicReader.Cell(new BlockPos(i,64,0),state));
                var bp=new LitematicReader.Blueprint("Snow",cells);
                var quote=RealtyQuote.calculateDetailed(cells,5,prices);
                check(quote.quote().materials()==4L*count&&quote.quote().labor()==5L*count&&quote.quote().unavailable().isEmpty(),"materials exclude bucket and separate labor");
                check(quote.cellCents().size()==count&&quote.cellCents().values().stream().allMatch(v->v==9L),"frozen placement and refund charge");
                var bill=RealtyQuote.catalogMaterials(bp);
                check(bill.special().size()==1&&bill.items().isEmpty(),"catalog represents snow as special block, not full bucket");
                check(bill.estimate(prices).complete()&&bill.estimate(prices).knownCents().longValueExact()==4L*count,"catalog estimate");
                var group=RealtyPaletteRows.summarize(bp).values().iterator().next();
                check(group.count==count&&group.units==count&&group.price(prices)==4L*count,"large palette matches quote");
                var packed=new RealtyLargePreflight.Material(material);
                packed.count=count;
                var total=packed.price.price(prices,packed.count);
                packed.unit=total.longValueExact()/count;packed.remainder=total.longValueExact()%count;
                check(packed.unit==4&&packed.remainder==0,"packed plan unit cost");
            }
        }
        var cells=List.of(new LitematicReader.Cell(BlockPos.ZERO,state));
        for(var prices:List.<BiFunction<Item,Integer,BigInteger>>of((i,n)->null,(i,n)->i==Items.BUCKET?BigInteger.valueOf(768):null,
                (i,n)->i==Items.POWDER_SNOW_BUCKET?BigInteger.valueOf(772):null,
                (i,n)->i==Items.BUCKET?BigInteger.valueOf(800):i==Items.POWDER_SNOW_BUCKET?BigInteger.valueOf(772):null)){
            var quote=RealtyQuote.calculateInventoryDetailed(cells,5,prices);
            check(quote.quote().unavailable().equals(List.of("minecraft:powder_snow"))&&quote.quote().stockBlocks().isEmpty()&&quote.cellCents().isEmpty(),"missing or inverted bucket price must fail closed");
            check(!RealtyQuote.catalogMaterials(new LitematicReader.Blueprint("Snow",cells)).estimate(prices).complete(),"incomplete catalog");
        }
        System.out.println("PASS: powder snow 4 cents per block, amount/refund, ordinary and packed material estimates, no bucket consumption, missing price safety.");
    }
}

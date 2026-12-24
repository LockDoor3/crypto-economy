package com.sss.cryptoeconomy.realty;

import java.math.BigInteger;
import java.util.List;
import java.util.function.BiFunction;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public final class RealtyPottedRowsTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var state=Blocks.POTTED_BLUE_ORCHID.defaultBlockState();
        var id=BuiltInRegistries.BLOCK.getKey(state.getBlock());
        BiFunction<Item,Integer,BigInteger> prices=(item,count)->item==Items.FLOWER_POT?BigInteger.valueOf(40L*count):
                item==Items.BLUE_ORCHID?BigInteger.valueOf(16L*count):null;
        var rows=RealtyPlacementData.pottedMaterialRows(id,state,2,1,false,prices,
                item->item==Items.FLOWER_POT?7:3,item->item==Items.FLOWER_POT?1:2);
        check(rows.size()==2,"pot and plant split");
        var pot=rows.get(0);
        var plant=rows.get(1);
        check(pot.icon().is(Items.FLOWER_POT)&&plant.icon().is(Items.BLUE_ORCHID)
                &&pot.name().equals(new net.minecraft.world.item.ItemStack(Items.FLOWER_POT).getHoverName())&&plant.name().equals(new net.minecraft.world.item.ItemStack(Items.BLUE_ORCHID).getHoverName()),
                "ingredient names and icons");
        check(pot.total()==2&&plant.total()==2&&pot.missing()==1&&plant.missing()==1
                &&pot.available()==7&&plant.available()==3,"each ingredient has its own inventory availability");
        check(pot.studyRequired()&&pot.unstudied().isEmpty()&&plant.unstudied().equals(List.of(Items.BLUE_ORCHID)),
                "ingredient research status follows the shop");
        check(pot.cents()==80L&&plant.cents()==32L&&pot.unitCents()==40L&&plant.unitCents()==16L,"ingredient prices");
        var bundle=RealtyPlacementData.pottedMaterialRows(id,state,2,2,false,
                (item,count)->item==Items.FLOWER_POT&&count==1?null:prices.apply(item,count),item->0,item->0);
        check(bundle.get(0).cents()==80L&&bundle.get(0).unitCents()==null,
                "do not invent a unit price from a valid grouped quote");
        var quote=RealtyQuote.calculateQuote(List.of(new LitematicReader.Cell(new BlockPos(0,64,0),state),
                new LitematicReader.Cell(new BlockPos(1,64,0),state)),100,prices);
        check(quote.materials()==pot.cents()+plant.cents()&&pot.includesLabor()&&!plant.includesLabor(),
                "server quote and single placement agree with split rows");
        check(!pot.key().equals(plant.key())&&pot.key().block().equals(plant.key().block()),
                "each row is focusable, Hide targets the same original block");
        var standalone=new RealtyPlacementData.MaterialRow(BuiltInRegistries.BLOCK.getKey(Blocks.FLOWER_POT),
                Component.literal("Standalone"),new ItemStack(Items.FLOWER_POT),1,1,1,40L,false);
        check(!standalone.key().block().equals(pot.key().block())&&pot.withHidden(true).hidden()
                &&plant.withHidden(true).hidden()&&!standalone.hidden(),"hide the pair, not a standalone ingredient");
        var unknown=RealtyPlacementData.pottedMaterialRows(id,state,2,-1,true,
                (item,count)->item==Items.FLOWER_POT?null:prices.apply(item,count),item->0,item->2);
        check(unknown.get(0).cents()==null&&unknown.get(1).cents()==32L
                &&unknown.stream().allMatch(row->row.hidden()&&row.missing()==-1&&!row.fromInventory()),
                "large palette rows preserve unknown site counts and independent prices; no stock fallback");
        var dead=Blocks.POTTED_DEAD_BUSH.defaultBlockState();
        var deadRows=RealtyPlacementData.pottedMaterialRows(BuiltInRegistries.BLOCK.getKey(dead.getBlock()),dead,
                1,1,false,prices,item->0,item->0);
        check(deadRows.get(1).icon().is(Items.DEAD_BUSH)&&!deadRows.get(0).key().equals(pot.key()),
                "all potted plants keep separate pair identities");
        check(RealtyPlacementData.pottedMaterialRows(standalone.id(),Blocks.FLOWER_POT.defaultBlockState(),
                1,1,false,prices,item->0,item->0).isEmpty(),"empty pot is unchanged");
        System.out.println("Potted material rows split prices and research without changing plan identity or duplicating labor.");
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}

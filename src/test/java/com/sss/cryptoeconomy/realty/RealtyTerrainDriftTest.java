package com.sss.cryptoeconomy.realty;

import com.sss.cryptoexchange.economy.RealtyWallet;
import java.lang.reflect.*;
import java.util.*;
import java.nio.file.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

public final class RealtyTerrainDriftTest {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    private static final RealtyInventoryMaterials.PlacementReceipt NONE=RealtyInventoryMaterials.PlacementReceipt.NONE;
    private static Field f(Class<?> c,String s)throws Exception{var v=c.getDeclaredField(s);v.setAccessible(true);return v;}
    private static Method m(Class<?> c,String s,Class<?>... t)throws Exception{var v=c.getDeclaredMethod(s,t);v.setAccessible(true);return v;}
    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        var a=Blocks.AIR.defaultBlockState();var cave=Blocks.CAVE_AIR.defaultBlockState();var dirt=Blocks.DIRT.defaultBlockState();var grass=Blocks.GRASS_BLOCK.defaultBlockState();
        var stone=Blocks.STONE.defaultBlockState();
        check(RealtyBuild.safeTerrainBeforeMatches(a,cave,false,true),"air variants equivalent");
        check(RealtyBuild.safeTerrainBeforeMatches(dirt,grass,false,true)&&RealtyBuild.safeTerrainBeforeMatches(grass,dirt,false,true),"natural grass spread and decay");
        check(RealtyBuild.safeTerrainBeforeMatches(grass,cave,false,true),"vanished ordinary terrain");
        check(!RealtyBuild.safeTerrainBeforeMatches(a,grass,false,true),"new solid never approved");
        check(!RealtyBuild.safeTerrainBeforeMatches(dirt,stone,false,true),"new non-equivalent solid blocked");
        for(var block:List.of(Blocks.CHEST,Blocks.BARREL,Blocks.WHITE_BED,Blocks.OAK_DOOR,Blocks.PISTON,Blocks.BEDROCK,Blocks.WATER,Blocks.LAVA))
            check(!RealtyBuild.safeTerrainBeforeMatches(block.defaultBlockState(),a,false,true),"protected/paired/technical expected state "+block);
        check(!RealtyBuild.safeTerrainBeforeMatches(grass,a,true,true)&&!RealtyBuild.safeTerrainBeforeMatches(grass,a,false,false),"device or non-full mode blocked");
        var dir=Files.createTempDirectory("realty-terrain-");
        try {
            for(int n:new int[]{10,RealtyPackedPlan.THRESHOLD})verify(dir.resolve("steps-"+n),n);
        }finally{try(var files=Files.list(dir)){for(Path x:files.toList())Files.deleteIfExists(x);}Files.delete(dir);}
        System.out.println("Safe terrain drift, no new solids, unbilled clear and placement, waived fees, normal and packed exact recovery passed.");
    }
    private static void verify(Path file,int n)throws Exception{
        Class<?> job=Class.forName(RealtyBuild.class.getName()+"$Job"),store=Class.forName(RealtyBuild.class.getName()+"$Store");
        var make=job.getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class);make.setAccessible(true);
        var read=store.getDeclaredConstructor(Path.class);read.setAccessible(true);
        var write=m(store,"write",job);var saved=f(store,"job");
        var match=m(job,"trySatisfyExisting",BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
        var drift=m(job,"allowsBeforeDrift",RealtyBuild.Step.class,BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
        var prove=m(job,"proveFirstPlacement",int.class,BlockState.class);var advance=m(job,"advance");var waived=m(job,"advance",boolean.class);var order=m(job,"order",String.class);
        var a=Blocks.AIR.defaultBlockState();var grass=Blocks.GRASS_BLOCK.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();
        var dirt=Blocks.DIRT.defaultBlockState();var cobble=Blocks.COBBLESTONE.defaultBlockState();
        var steps=new ArrayList<RealtyBuild.Step>();long total=0;
        for(int i=0;i<n;i++){
            var before=i==0||i==1?grass:i==3?dirt:a;
            var target=i==0?a:i==3?cobble:stone;
            long fee=i==0||i==1||i==3?10L:0L,cost=i==0?fee:100L+fee;
            steps.add(new RealtyBuild.Step(new BlockPos(i%73,64,i/73),before,target,cost,fee));total+=cost;
        }
        var range=new RealtyPlacementRange(new BlockPos(32,64,32),200);
        var j=make.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,false,total,steps,"Terrain",1L,100L,true,true,range,RealtyWallet.ORDER_FEE_CENTS,true);
        check(!(boolean)match.invoke(j,a,true,NONE)&&!(boolean)match.invoke(j,a,false,RealtyInventoryMaterials.PlacementReceipt.EXACT),"device or receipt never a free step");
        check((boolean)match.invoke(j,Blocks.CAVE_AIR.defaultBlockState(),false,NONE),"already empty clear is unbilled");
        check(!(boolean)prove.invoke(j,0,a),"clear never proves a fee");
        check((boolean)drift.invoke(j,steps.get(1),a,false,NONE),"approved vanished ordinary block can be placed into without removal fee");
        waived.invoke(j,true);
        check((boolean)prove.invoke(j,1,stone),"actual paid placement proves fee");
        check((boolean)match.invoke(j,stone,false,NONE),"already satisfied solid is unbilled");
        check((boolean)drift.invoke(j,steps.get(3),grass,false,NONE),"approved terrain drift");
        advance.invoke(j);
        check((int)m(job,"remainingSolids").invoke(j)==n-4&&(int)m(job,"placedSolids").invoke(j)==2,"clears and skipped solids do not corrupt speed counts");
        var partial=(RealtyBuild.Order)order.invoke(j,"cancelled");
        check(partial.placed()==2&&partial.clearsDone()==0&&partial.spent()==210&&partial.spentReplacement()==10,"only actual work and one removal billed");
        var writer=read.newInstance(file);write.invoke(writer,j);
        var tag=NbtIo.readCompressed(file.toFile());check(tag.getInt("version")==17 && BitSet.valueOf(tag.getLongArray("satisfiedExisting")).equals(BitSet.valueOf(new long[]{5L})) && BitSet.valueOf(tag.getLongArray("waivedBreak")).equals(BitSet.valueOf(new long[]{2L})),"separate terrain journal");
        j=saved.get(read.newInstance(file));check(j!=null,"reload before next work");
        check(!(boolean)match.invoke(j,stone,false,NONE),"restored exact-looking suffix is not automatically refundable");
        check(!(boolean)drift.invoke(j,steps.get(1),a,false,NONE),"restored waiver remains conservative");
        check((int)m(job,"remainingSolids").invoke(j)==n-4&&(int)m(job,"placedSolids").invoke(j)==2,"restart keeps solids and skipped clears");
        partial=(RealtyBuild.Order)order.invoke(j,"cancelled");
        check(partial.placed()==2&&partial.clearsDone()==0&&partial.spent()==210&&partial.spentReplacement()==10,"restart keeps only actual work billed");
        while(f(job,"cursor").getInt(j)<n)advance.invoke(j);
        write.invoke(writer,j);
        j=saved.get(read.newInstance(file));check(j!=null,"restart terminal");
        var terminal=(RealtyBuild.Order)order.invoke(j,"completed_partial");
        check(terminal.placed()==n-2&&terminal.spent()==total-120&&terminal.refund()==120&&terminal.spentReplacement()==10,"all three unbilled parts refunded exactly");
        var mat=(RealtyOrderMaterials.Accumulator)f(job,"materials").get(j);
        check(mat.snapshot().matches(terminal),"material totals reconcile after normal/packed restart");
        var wrong=NbtIo.readCompressed(file.toFile());wrong.putLongArray("waivedBreak",new long[]{3L});NbtIo.writeCompressed(wrong,file.toFile());
        check(saved.get(read.newInstance(file))==null,"overlapping skip/waiver rejected");
        // A fully placed order can still refund its unused removal fee; receipt remains material-consistent.
        var single=List.of(new RealtyBuild.Step(new BlockPos(0,64,0),dirt,stone,110,10));
        var all=make.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,false,110L,single,"Fee only",1L,100L,true,true,range,0L,true);
        waived.invoke(all,true);var receipt=(RealtyBuild.Order)order.invoke(all,"completed");
        check(receipt.placed()==1&&receipt.spent()==100&&receipt.refund()==10&&receipt.spentReplacement()==0,"fully placed with fee-only refund");
        m(RealtyOrderHistory.class,"validate",RealtyBuild.Order.class).invoke(null,receipt);
        check(((RealtyOrderMaterials.Accumulator)f(job,"materials").get(all)).snapshot().matches(receipt),"fully placed receipt snapshot");
        var stock=make.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,false,110L,single,"Stock",1L,100L,true,true,range,0L,true);
        m(job,"useStock",Set.class).invoke(stock,Set.of("minecraft:stone"));
        check(!(boolean)drift.invoke(stock,single.get(0),a,false,NONE),"stock debit recovery is never rewritten by fee waiver");
        var fluid=List.of(new RealtyBuild.Step(new BlockPos(0,64,0),dirt,Blocks.WATER.defaultBlockState(),110,10));
        var water=make.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,false,110L,fluid,"Water placement",1L,100L,true,true,range,0L,true);
        check((boolean)drift.invoke(water,fluid.get(0),a,false,NONE),"approved source placement still proceeds when its old ordinary block vanished");
    }
}

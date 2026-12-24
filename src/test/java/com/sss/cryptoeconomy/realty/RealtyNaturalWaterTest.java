package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.PortNbt;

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

public final class RealtyNaturalWaterTest {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    private static final RealtyInventoryMaterials.PlacementReceipt NONE=RealtyInventoryMaterials.PlacementReceipt.NONE;
    private static Field f(Class<?> c,String s)throws Exception{var v=c.getDeclaredField(s);v.setAccessible(true);return v;}
    private static Method m(Class<?> c,String s,Class<?>... t)throws Exception{var v=c.getDeclaredMethod(s,t);v.setAccessible(true);return v;}
    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        var dir=Files.createTempDirectory("realty-water-");
        try {
            for(int n:new int[]{10,RealtyPackedPlan.THRESHOLD})for(boolean stock:new boolean[]{false,true})
                verify(dir.resolve("steps-"+n+"-"+stock),n,stock);
        }finally{try(var files=Files.list(dir)){for(Path x:files.toList())Files.deleteIfExists(x);}Files.delete(dir);}
        System.out.println("Exact ambient water identity, rejection boundaries, fee/stock separation, normal and packed refunds across repeated reloads passed.");
    }
    private static void verify(Path file,int n,boolean withStock)throws Exception{
        Class<?> job=Class.forName(RealtyBuild.class.getName()+"$Job"),store=Class.forName(RealtyBuild.class.getName()+"$Store");
        var make=job.getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class);make.setAccessible(true);
        var read=store.getDeclaredConstructor(Path.class);read.setAccessible(true);
        var write=m(store,"write",job);var saved=f(store,"job");
        var match=m(job,"trySatisfyFluid",BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
        var prove=m(job,"proveFirstPlacement",int.class,BlockState.class);var advance=m(job,"advance");var order=m(job,"order",String.class);
        var a=Blocks.AIR.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();
        var source=Blocks.WATER.defaultBlockState();var w4=source.setValue(LiquidBlock.LEVEL,4);var lava=Blocks.LAVA.defaultBlockState();
        var lavaFall=lava.setValue(LiquidBlock.LEVEL,8);var lavaFlow=lava.setValue(LiquidBlock.LEVEL,1);
        for(int level=0;level<=15;level++)for(var fluid:List.of(source,lava))
            check(RealtyBuild.looseFlow(fluid.setValue(LiquidBlock.LEVEL,level))==(level>0),"all levels including falling");
        var slab=Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED,true);
        var steps=new ArrayList<RealtyBuild.Step>();long total=0;
        for(int i=0;i<n;i++){
            var before=i==4?stone:a;
            var target=switch(i){case 0,3,4->w4;case 2->source;case 5->lava;case 6->slab;case 7->Blocks.COBBLESTONE.defaultBlockState();case 8->lavaFall;case 9->lavaFlow;default->stone;};
            long fee=i==4?10L:0L,cost=100L+fee+(i==3?1L:i==1?7L:i==5||i==8?64L:0L);
            steps.add(new RealtyBuild.Step(new BlockPos(i%73,64,i/73),before,target,cost,fee));total+=cost;
        }
        var j=make.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,false,total,steps,"Water",1L,100L,true,true,
                new RealtyPlacementRange(new BlockPos(32,64,32),200),RealtyWallet.ORDER_FEE_CENTS,true);
        if(withStock)m(job,"useStock",Set.class).invoke(j,Set.of("minecraft:cobblestone"));
        for(var other:List.of(a,stone,source,lava,slab,w4.setValue(LiquidBlock.LEVEL,5)))
            check(!(boolean)match.invoke(j,other,false,NONE),"different actual state is not satisfied");
        var flow=m(job,"mayPlaceIntoFlow",RealtyBuild.Step.class,BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
        check((boolean)flow.invoke(j,steps.get(2),w4,false,NONE),"source placement into later flow requires actual work");
        check((boolean)flow.invoke(j,steps.get(0),w4.setValue(LiquidBlock.LEVEL,5),false,NONE),"different flowing levels can be placed exactly");
        check(!(boolean)flow.invoke(j,steps.get(0),source,false,NONE),"never destroy an existing source to build a flow");
        check(!(boolean)flow.invoke(j,steps.get(0),w4,false,NONE),"exact match must not be a paid replacement");
        check(!(boolean)flow.invoke(j,steps.get(4),w4,false,NONE),"no water exception outside frozen AIR origin");
        for(var passing:List.of(w4,lavaFlow,lavaFall))for(int i:new int[]{1,2,5,6,7})
            check((boolean)flow.invoke(j,steps.get(i),passing,false,NONE),"moving water/lava can receive a different confirmed ordinary block, waterlogged block or source via paid placement");
        for(var blocked:List.of(source,lava,slab,Blocks.CHEST.defaultBlockState()))
            check(!(boolean)flow.invoke(j,steps.get(1),blocked,false,NONE),"existing source, waterlogged or container is not replaceable flow");
        check(!(boolean)flow.invoke(j,steps.get(2),w4,true,NONE) && !(boolean)flow.invoke(j,steps.get(2),w4,false,RealtyInventoryMaterials.PlacementReceipt.EXACT),"no paid receipt or block entity can authorize water replacement");
        check(!(boolean)match.invoke(j,w4,true,NONE),"block entity not accepted");
        for(var receipt:RealtyInventoryMaterials.PlacementReceipt.values())if(receipt!=NONE)
            check(!(boolean)match.invoke(j,w4,false,receipt),"paid or ambiguous receipt is not a free step");
        check((boolean)match.invoke(j,w4,false,NONE),"real level 4 reproduced");
        check(!(boolean)prove.invoke(j,0,w4),"a naturally satisfied first step never proves a fee");
        check(!(boolean)match.invoke(j,w4,false,NONE),"retry cannot skip next solid");
        var first=(RealtyBuild.Order)order.invoke(j,"cancelled");
        check(first.spent()==0 && first.orderFeeSpent()==0 && first.placed()==0 && first.refund()==total,"no work charged and no counterfeit first receipt");
        advance.invoke(j);check((boolean)prove.invoke(j,1,stone),"actual following solid can earn the fee");
        check(!(boolean)match.invoke(j,w4,false,NONE),"flow does not substitute for a source");
        check((boolean)match.invoke(j,source,false,NONE),"exact source qualifies without generating another");
        var writer=read.newInstance(file);write.invoke(writer,j);
        var tag=NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.create(256L*1024*1024));check(tag.getIntOr("version",0)==15 && BitSet.valueOf(PortNbt.longArray(tag,"satisfiedWater")).equals(BitSet.valueOf(new long[]{5L})) && !tag.contains("skippedStock"),"distinct water checkpoint");
        j=saved.get(read.newInstance(file));check(j!=null,"reload before next work");
        var partial=(RealtyBuild.Order)order.invoke(j,"cancelled");
        check(partial.placed()==1 && partial.spent()==107 && partial.refund()==total-107 && f(job,"verifiedFeeStep").getInt(j)==1,"one actual bill survives reload");
        check((boolean)match.invoke(j,w4,false,NONE),"exact old paid water flow is unbilled at original quote");
        check(!(boolean)match.invoke(j,w4,false,NONE),"nonair confirmed origin is not free");advance.invoke(j);
        check(!(boolean)match.invoke(j,lava,false,NONE),"existing exact paid lava source cannot be claimed");advance.invoke(j);
        check(!(boolean)match.invoke(j,slab,false,NONE),"waterlogged solid excluded");advance.invoke(j);
        if(withStock){
            f(job,"skipBudget").set(j,new HashMap<>(Map.of(Blocks.COBBLESTONE,1)));
            check((boolean)m(job,"trySkip",Block.class,int.class).invoke(j,Blocks.COBBLESTONE,0),"ordinary authorized stock skip coexists");
        }else advance.invoke(j);
        check(!(boolean)match.invoke(j,w4,false,NONE),"water is not a lava match");
        check((boolean)match.invoke(j,lavaFall,false,NONE),"frozen paid falling lava is satisfied without second work or material");
        check((boolean)match.invoke(j,lavaFlow,false,NONE),"matching free lava flow is satisfied without billing");
        while(f(job,"cursor").getInt(j)<n)advance.invoke(j);
        var checkpoint=m(store,"write",job);checkpoint.invoke(writer,j);
        for(int pass=0;pass<2;pass++){
            var disk=read.newInstance(file);j=saved.get(disk);check(j!=null,"repeat final reload");
            var terminal=(RealtyBuild.Order)order.invoke(j,"completed_partial");
            long refund=200L+101L+164L+100L+(withStock?100L:0L);
            check(terminal.placed()==n-5-(withStock?1:0) && terminal.spent()==total-refund && terminal.refund()==refund && terminal.spent()+terminal.refund()==terminal.charged(),"exact unspent labor, placed, skipped and refund on restart");
            check(f(job,"verifiedFeeStep").getInt(j)==1 && !(boolean)match.invoke(j,source,false,NONE),"no replay at end");
            write.invoke(disk,j);
        }
        var clean=NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.create(256L*1024*1024));check(clean.getIntOr("version",0)==16 && clean.getIntOr("flowBase",0)==15,"v15 remains intact under v16");
        var wrong=clean.copy();
        wrong.putLongArray("satisfiedFlow",new long[]{32L});NbtIo.writeCompressed(wrong,file);
        check(saved.get(read.newInstance(file))==null,"cannot reinterpret paid lava source as unbilled flow");
        wrong=clean.copy();
        wrong.putLongArray("satisfiedWater",new long[]{33L});NbtIo.writeCompressed(wrong,file);
        check(saved.get(read.newInstance(file))==null,"cannot forge lava as free water");
        wrong=clean.copy();wrong.putInt("feePlacementProof",0);NbtIo.writeCompressed(wrong,file);
        check(saved.get(read.newInstance(file))==null,"cannot use a free step as fee proof");
        wrong=clean.copy();wrong.putInt("version",wrong.getIntOr("flowBase",0));NbtIo.writeCompressed(wrong,file);
        check(saved.get(read.newInstance(file))==null,"unversioned flow footprint rejected");
    }
}

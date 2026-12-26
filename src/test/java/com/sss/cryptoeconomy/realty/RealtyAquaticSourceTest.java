package com.sss.cryptoeconomy.realty;

import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class RealtyAquaticSourceTest {
    private static final RealtyInventoryMaterials.PlacementReceipt NONE=RealtyInventoryMaterials.PlacementReceipt.NONE;
    private static final long RATE=15000;
    private static Class<?> jobType,storeType;
    private static Constructor<?> jobCtor,storeCtor;
    private static int checks;
    private static void must(boolean v,String why){checks++;if(!v)throw new AssertionError(why);}
    private static Field f(Class<?> c,String s)throws Exception{var v=c.getDeclaredField(s);v.setAccessible(true);return v;}
    private static Method m(Class<?> c,String s,Class<?>... t)throws Exception{var v=c.getDeclaredMethod(s,t);v.setAccessible(true);return v;}
    private static int cursor(Object j)throws Exception{return f(jobType,"cursor").getInt(j);}
    private static RealtyBuild.Step step(Object j,int at)throws Exception{return (RealtyBuild.Step)m(jobType,"stepAt",int.class).invoke(j,at);}
    private static RealtyBuild.Order order(Object j)throws Exception{return (RealtyBuild.Order)m(jobType,"order",String.class).invoke(j,"cancelled");}
    private static boolean skip(Object j,BlockState actual,boolean entity,RealtyInventoryMaterials.PlacementReceipt receipt)throws Exception{
        return (boolean)m(jobType,"trySatisfyFluid",BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class).invoke(j,actual,entity,receipt);
    }
    private static Object open(Path path)throws Exception{
        var store=storeCtor.newInstance(path);must(f(storeType,"healthy").getBoolean(store),"valid store");
        return store;
    }
    private static Object load(Object store)throws Exception{var job=f(storeType,"job").get(store);must(job!=null,"loaded job");return job;}
    private static void save(Object store,Object job)throws Exception{m(storeType,"write",jobType).invoke(store,job);}
    private static Object make(List<RealtyBuild.Step> steps,boolean exact)throws Exception{
        long total=steps.stream().mapToLong(RealtyBuild.Step::cost).sum();
        return jobCtor.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,false,total,steps,"Water",1L,RATE,false,true,
            new RealtyPlacementRange(new BlockPos(0,0,0),500),0L,exact);
    }
    private static RealtyBuild.Step row(BlockState before,BlockState target,long cost,long fee){
        return new RealtyBuild.Step(BlockPos.ZERO,before,target,cost,fee);
    }
    private static void verifyPredicates()throws Exception{
        var water=Blocks.WATER.defaultBlockState();var air=Blocks.AIR.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();
        var slab=Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
        var chest=Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
        for(var block:List.of(Blocks.KELP,Blocks.KELP_PLANT,Blocks.SEAGRASS,Blocks.TALL_SEAGRASS))
            for(var plant:block.getStateDefinition().getPossibleStates()){
                must(RealtyBuild.waterSatisfiedByPlant(water,plant,false),"actual native plant source");
                must(!RealtyBuild.waterSatisfiedByPlant(water,plant,true),"unexpected BE protected");
                for(var target:List.of(air,stone,slab,chest,Blocks.LAVA.defaultBlockState(),Blocks.BUBBLE_COLUMN.defaultBlockState(),water.setValue(LiquidBlock.LEVEL,1),plant))
                    must(!RealtyBuild.waterSatisfiedByPlant(target,plant,false),"only ordinary water source target");
                must(!RealtyBuild.waterSource(plant)&&!RealtyBuild.looseFluid(plant),"plant is not removable loose fluid");
                must(!RealtyBuild.frozenBeforeMatches(water,plant,true),"not consent to destroy plant");
                must(!RealtyBuild.placementMatches(water,plant)&&!RealtyBuild.paidPlacementVisible(water,plant,false),"not proof of paid water");
                must(!RealtyBuild.retainsWaterSource(plant,slab),"never authorize replacing plant with waterlogged block");
                for(var observed:List.of(air,stone,slab,chest,water,Blocks.BUBBLE_COLUMN.defaultBlockState(),Blocks.LAVA.defaultBlockState()))
                    must(!RealtyBuild.waterSatisfiedByPlant(water,observed,false),"not arbitrary waterlogged block");
                var free=row(air,water,RATE,0);
                var j=make(List.of(free),true);
                for(var receipt:RealtyInventoryMaterials.PlacementReceipt.values())if(receipt!=NONE)
                    must(!skip(j,plant,false,receipt),"paid or ambiguous receipt remains strict");
                must(!skip(j,plant,true,NONE),"BE guard");
                for(var step:List.of(row(stone,water,RATE+1,1),row(air,water,RATE+1,0),row(air,stone,RATE,0),
                                     row(air,water.setValue(LiquidBlock.LEVEL,1),RATE,0),row(air,slab,RATE,0),row(air,Blocks.LAVA.defaultBlockState(),RATE,0))){
                    var rejected=make(List.of(step),true);
                    must(!skip(rejected,plant,false,NONE)&&cursor(rejected)==0,"no exception for paid material, different target or confirmed removal");
                }
                var legacy=make(List.of(free),false);
                must(!skip(legacy,plant,false,NONE),"legacy unproven quote not refunded");
                must(skip(j,plant,false,NONE)&&cursor(j)==1,"one exact free source satisfied once");
                must(!skip(j,plant,false,NONE),"no double advance");
                var bill=order(j);
                must(bill.spent()==0&&bill.refund()==RATE&&bill.placed()==0,"no debit, payment proof, or placement count");
            }
    }
    private static void verifyStore(Path path,boolean packed)throws Exception{
        var water=Blocks.WATER.defaultBlockState();var air=Blocks.AIR.defaultBlockState();
        var rows=new ArrayList<RealtyBuild.Step>();
        int n=packed?RealtyPackedPlan.THRESHOLD:4;
        for(int i=0;i<n;i++)rows.add(new RealtyBuild.Step(new BlockPos(i%73,0,i/73),air,water,RATE,0));
        var job=make(rows,true);
        var store=open(path);
        save(store,job);
        for(var plant:List.of(Blocks.KELP.defaultBlockState(),Blocks.KELP_PLANT.defaultBlockState(),Blocks.SEAGRASS.defaultBlockState(),Blocks.TALL_SEAGRASS.defaultBlockState())){
            must(skip(job,plant,false,NONE),"source satisfied");
            save(store,job);store=open(path);job=load(store);
            must(order(job).spent()==0&&order(job).refund()==n*RATE&&order(job).placed()==0,"same accounting after reload");
            must(((BitSet)f(jobType,"satisfiedWater").get(job)).cardinality()==cursor(job),"durable no-work source bitset");
        }
        must(cursor(job)==4,"exactly four skips");
    }
    private static void verifyCopiedOrder(Path src,Path dst)throws Exception{
        var srcPlan=src.resolveSibling(src.getFileName()+".plan");
        var dstPlan=dst.resolveSibling(dst.getFileName()+".plan");
        Files.copy(src,dst);Files.copy(srcPlan,dstPlan);
        var original=Files.readAllBytes(src);var plan=Files.readAllBytes(srcPlan);
        var store=open(dst);var job=load(store);
        int start=cursor(job);var row=step(job,start);
        must(start==400032&&row.pos().equals(new BlockPos(-494,-12,118))&&row.before().isAir()
            &&row.after().is(Blocks.WATER)&&row.cost()==RATE&&row.breakFee()==0,"exact user checkpoint from logs");
        var before=order(job);var plant=Blocks.KELP.defaultBlockState().setValue(BlockStateProperties.AGE_25,15);
        must(skip(job,plant,false,NONE),"real paused frozen cell accepts observed native Kelp");
        must(cursor(job)==start+1,"next real queue cell reached");
        save(store,job);job=load(open(dst));var after=order(job);
        must(cursor(job)==start+1&&before.placed()==after.placed()&&before.spent()==after.spent()&&before.refund()==after.refund(),"unchanged paid prefix, reserve and refund after reload");
        must(((BitSet)f(jobType,"satisfiedWater").get(job)).get(start),"real cursor skip persisted");
        must(Arrays.equals(plan,Files.readAllBytes(dstPlan))&&Arrays.equals(plan,Files.readAllBytes(srcPlan))&&Arrays.equals(original,Files.readAllBytes(src)),"immutable paid plan and input copy unchanged");
        System.out.println("PASS: real Base checkpoint ("+start+" -> "+cursor(job)+") at "+row.pos()+"; no charge, no mutation to real world, restart-safe source skip.");
    }
    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        jobType=Class.forName(RealtyBuild.class.getName()+"$Job");
        storeType=Class.forName(RealtyBuild.class.getName()+"$Store");
        jobCtor=jobType.getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class);jobCtor.setAccessible(true);
        storeCtor=storeType.getDeclaredConstructor(Path.class);storeCtor.setAccessible(true);
        verifyPredicates();
        var dir=Files.createTempDirectory("realty-aquatic-source");
        try{
            verifyStore(dir.resolve("inline.dat"),false);verifyStore(dir.resolve("packed.dat"),true);
            if(args.length>0)verifyCopiedOrder(Path.of(args[0]),dir.resolve("copied.dat"));
        }finally{try(var files=Files.list(dir)){for(var q:files.toList())Files.delete(q);}Files.delete(dir);}
        System.out.println("RealtyAquaticSourceTest PASS: "+checks+" checks; all native plant states, exact source-only scope, no debit, durable accounting.");
    }
}

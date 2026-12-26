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
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Water carried by vanilla aquatic plants satisfies only a free, as-yet-unplaced water-source cell. */
public final class RealtyAquaticWaterTest {
    private static int checks;
    private static void must(boolean v,String s){checks++;if(!v)throw new AssertionError(s);}
    private static Field f(Class<?> c,String s)throws Exception{var v=c.getDeclaredField(s);v.setAccessible(true);return v;}
    private static Method m(Class<?> c,String s,Class<?>... t)throws Exception{var v=c.getDeclaredMethod(s,t);v.setAccessible(true);return v;}
    private static final RealtyInventoryMaterials.PlacementReceipt NONE=RealtyInventoryMaterials.PlacementReceipt.NONE;
    private static Class<?> jobType,storeType;private static Constructor<?> make,open;
    private static Method satisfy,advance,order,write;
    private static final long RATE=100L;
    private static Object job(List<RealtyBuild.Step> rows,boolean full)throws Exception{
        long total=0;for(var step:rows)total=Math.addExact(total,step.cost());
        return make.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,false,total,rows,"aquatic water",1L,RATE,full,true,
                new RealtyPlacementRange(new BlockPos(0,1,0),500),0L,true);
    }
    private static RealtyBuild.Step cell(BlockState before,BlockState target,long cost,long fee){
        return new RealtyBuild.Step(new BlockPos(1,1,1),before,target,cost,fee);
    }
    private static Object reload(Path file)throws Exception{
        var store=open.newInstance(file);must(f(storeType,"healthy").getBoolean(store),"valid checkpoint");
        var j=f(storeType,"job").get(store);must(j!=null,"job reloaded");return j;
    }
    private static RealtyBuild.Order status(Object j)throws Exception{return (RealtyBuild.Order)order.invoke(j,"paused_by_player");}
    private static void rejects(BlockState observed,RealtyBuild.Step step,boolean full)throws Exception{
        var j=job(List.of(step),full);
        must(!(boolean)satisfy.invoke(j,observed,false,NONE),"non-free water/other target cannot use plant satisfaction: "+step);
        must(f(jobType,"cursor").getInt(j)==0&&f(jobType,"spent").getLong(j)==0,"rejected attempt has no accounting side effect");
    }
    private static void exactCheckpoint(Path path,boolean packed,List<BlockState> plants)throws Exception{
        var air=Blocks.AIR.defaultBlockState();var water=Blocks.WATER.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();
        var rows=new ArrayList<RealtyBuild.Step>();
        for(int i=0;i<plants.size();i++)rows.add(new RealtyBuild.Step(new BlockPos(i+1,1,0),air,water,RATE,0));
        if(packed)for(int i=0;i<RealtyPackedPlan.THRESHOLD;i++)
            rows.add(new RealtyBuild.Step(new BlockPos(10+i%80,1,10+i/80),air,stone,RATE+1,0));
        else rows.add(new RealtyBuild.Step(new BlockPos(1,1,2),air,stone,RATE+1,0));
        var store=open.newInstance(path);var j=job(rows,false);write.invoke(store,j);
        var original=packed?Files.readAllBytes(path.resolveSibling(path.getFileName()+".plan")):new byte[0];
        // Always start from a restored manifest: natural plant growth may have happened since save.
        j=reload(path);
        for(int i=0;i<plants.size();i++){
            var plant=plants.get(i);
            must(!(boolean)satisfy.invoke(j,plant,true,NONE),"block entity guard");
            for(var receipt:RealtyInventoryMaterials.PlacementReceipt.values())if(receipt!=NONE)
                must(!(boolean)satisfy.invoke(j,plant,false,receipt),"paid/ambiguous receipt no skip");
            must((boolean)satisfy.invoke(j,plant,false,NONE),"real plant source accepted "+plant);
            must(status(j).placed()==0&&status(j).spent()==0,"no placement, charge, or fee proof");
            must(f(jobType,"verifiedFeeStep").getInt(j)==-1,"no new placement proof");
            var bits=(BitSet)f(jobType,"satisfiedWater").get(j);
            must(bits.cardinality()==i+1,"v15 preserves exact identity");
        }
        store=open.newInstance(path);write.invoke(store,j);
        j=reload(path);
        must(f(jobType,"cursor").getInt(j)==plants.size(),"retained cursor after native reread");
        must(((BitSet)f(jobType,"satisfiedWater").get(j)).cardinality()==plants.size()&&status(j).spent()==0,"saved unbilled water prefix");
        must(!(boolean)satisfy.invoke(j,plants.get(0),false,NONE),"cannot skip following ordinary paid block");
        while(f(jobType,"cursor").getInt(j)<rows.size())advance.invoke(j);
        store=open.newInstance(path);write.invoke(store,j);j=reload(path);
        var last=status(j);
        int paid=rows.size()-plants.size();
        must(last.placed()==paid&&last.spent()==paid*(RATE+1)&&last.refund()==plants.size()*RATE,"final paid solid count and unbilled water refund");
        if(packed)must(Arrays.equals(original,Files.readAllBytes(path.resolveSibling(path.getFileName()+".plan"))),"packed immutable plan unchanged");
    }
    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        var air=Blocks.AIR.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();var water=Blocks.WATER.defaultBlockState();
        var flowing=water.setValue(LiquidBlock.LEVEL,4);var lava=Blocks.LAVA.defaultBlockState();
        var wet=Blocks.QUARTZ_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
        var chest=Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
        var plants=new ArrayList<BlockState>();
        for(var block:List.of(Blocks.AIR,Blocks.STONE,Blocks.WATER,Blocks.LAVA,Blocks.KELP,Blocks.KELP_PLANT,Blocks.SEAGRASS,Blocks.TALL_SEAGRASS,Blocks.BUBBLE_COLUMN,Blocks.QUARTZ_SLAB,Blocks.CHEST))
            for(var state:block.getStateDefinition().getPossibleStates()){state.initCache();if(RealtyBuild.aquaticPlant(state))plants.add(state);}
        for(var plant:plants){
            must(RealtyBuild.waterSatisfiedByPlant(water,plant,false),"native source-carrying plant: "+plant);
            must(!RealtyBuild.waterSatisfiedByPlant(water,plant,true),"unexpected device retained");
            for(var target:List.of(air,stone,flowing,lava,wet,Blocks.BUBBLE_COLUMN.defaultBlockState(),plant))
                must(!RealtyBuild.waterSatisfiedByPlant(target,plant,false),"only water source target");
            must(!RealtyBuild.waterSource(plant)&&!RealtyBuild.looseFluid(plant),"plant is not loose water");
            must(!RealtyBuild.placementMatches(water,plant)&&!RealtyBuild.paidPlacementVisible(water,plant,false),"no shared equality or paid receipt");
            must(!RealtyBuild.frozenBeforeMatches(water,plant,true)&&!RealtyBuild.retainsWaterSource(plant,wet),"no change in destruction/embedding consent");
            must(RealtyBuild.quotedPlacementBefore(plant,water,false)==plant,"no replacement authorization");
            must(!RealtyPreview.marksConflict(plant,water,false)&&RealtyPreview.marksConflict(plant,water,true),"preview matches no-op, device still conflict");
            must(RealtyPreview.marksConflict(plant,stone,false),"dry target unchanged");
        }
        for(var actual:List.of(water,flowing,air,lava,wet,chest,Blocks.BUBBLE_COLUMN.defaultBlockState()))
            must(!RealtyBuild.waterSatisfiedByPlant(water,actual,false),"new predicate recognizes only four aquatic blocks");
        jobType=Class.forName(RealtyBuild.class.getName()+"$Job");storeType=Class.forName(RealtyBuild.class.getName()+"$Store");
        make=jobType.getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class);make.setAccessible(true);
        open=storeType.getDeclaredConstructor(Path.class);open.setAccessible(true);
        satisfy=m(jobType,"trySatisfyFluid",BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
        advance=m(jobType,"advance");order=m(jobType,"order",String.class);write=m(storeType,"write",jobType);
        var exemplar=plants.get(0);
        rejects(exemplar,cell(stone,water,RATE+10,10),true);
        rejects(exemplar,cell(air,water,RATE+1,0),false);
        rejects(exemplar,cell(air,flowing,RATE,0),false);
        rejects(exemplar,cell(air,lava,RATE+32,0),false);
        rejects(exemplar,cell(air,stone,RATE+1,0),false);
        rejects(exemplar,cell(air,wet,RATE+1,0),false);
        var temp=Files.createTempDirectory("realty-aquatic-water-native");
        try{exactCheckpoint(temp.resolve("inline.dat"),false,plants);exactCheckpoint(temp.resolve("packed.dat"),true,plants);}
        finally{try(var files=Files.list(temp)){for(var p:files.toList())Files.delete(p);}Files.delete(temp);}
        System.out.println("RealtyAquaticWaterTest PASS: "+checks+" checks; "+plants.size()+" native aquatic states, exact v15 accounting inline/packed restored, preview and strict protection.");
    }
}

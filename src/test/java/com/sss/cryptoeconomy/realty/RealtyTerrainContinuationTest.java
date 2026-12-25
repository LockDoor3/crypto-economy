package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.PortNbt;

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

/** Exercise the production drift classifier, the live queue and its persisted financial prefix. */
public final class RealtyTerrainContinuationTest {
    private static void check(boolean yes,String context){if(!yes)throw new AssertionError(context);}
    private static Field f(Class<?> c,String s)throws Exception{var v=c.getDeclaredField(s);v.setAccessible(true);return v;}
    private static Method m(Class<?> c,String s,Class<?>... t)throws Exception{var v=c.getDeclaredMethod(s,t);v.setAccessible(true);return v;}
    private static final RealtyInventoryMaterials.PlacementReceipt NONE=RealtyInventoryMaterials.PlacementReceipt.NONE;

    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var air=Blocks.AIR.defaultBlockState();var cave=Blocks.CAVE_AIR.defaultBlockState();
        var dirt=Blocks.DIRT.defaultBlockState();var grass=Blocks.GRASS_BLOCK.defaultBlockState();
        var snowy=grass.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.SNOWY,true);
        var stone=Blocks.STONE.defaultBlockState();
        var chest=Blocks.CHEST.defaultBlockState();var bed=Blocks.BED.white().defaultBlockState();
        var source=Blocks.LAVA.defaultBlockState();
        var quoted=new RealtyBuild.Step(BlockPos.ZERO,dirt,stone,111,10);
        check(RealtyBuild.safeTerrainBeforeMatches(quoted,grass,false,true),"grass grew on quoted dirt");
        check(RealtyBuild.safeTerrainBeforeMatches(new RealtyBuild.Step(BlockPos.ZERO,grass,stone,111,10),snowy,false,true),"snowy toggle");
        check(RealtyBuild.safeTerrainBeforeMatches(new RealtyBuild.Step(BlockPos.ZERO,air,stone,101,0),cave,false,true),"air variants equivalent");
        check(!RealtyBuild.safeTerrainBeforeMatches(quoted,grass,true,true),"unexpected device protected");
        check(!RealtyBuild.safeTerrainBeforeMatches(quoted,grass,false,false),"mode not approved");
        check(!RealtyBuild.safeTerrainBeforeMatches(new RealtyBuild.Step(BlockPos.ZERO,air,stone,101,0),grass,false,true),"new grass on air isn't quoted for removal");
        check(!RealtyBuild.safeTerrainBeforeMatches(quoted,Blocks.DIAMOND_BLOCK.defaultBlockState(),false,true),"new valuable block protected");
        check(!RealtyBuild.safeTerrainBeforeMatches(quoted,chest,true,true),"real container protected");
        check(!RealtyBuild.eligibleMissingReplacement(new RealtyBuild.Step(BlockPos.ZERO,chest,stone,111,10)),"missing chest requires explicit verification");
        check(!RealtyBuild.eligibleMissingReplacement(new RealtyBuild.Step(BlockPos.ZERO,bed,stone,111,10)),"paired block still protected");
        check(!RealtyBuild.eligibleSatisfiedExisting(new RealtyBuild.Step(BlockPos.ZERO,air,source,201,0)),"sources preserve existing semantics");
        check(!RealtyBuild.ordinaryDriftBlock(Blocks.IRON_DOOR.defaultBlockState()),"paired door protected");
        check(!RealtyBuild.ordinaryDriftBlock(Blocks.BEDROCK.defaultBlockState()),"technical block protected");
        check(RealtyBuild.eligibleMissingReplacement(quoted),"missing ordinary quoted block may waive unperformed break");
        Path dir=Files.createTempDirectory("realty-terrain-");
        try {
            for(int n:new int[]{7,RealtyPackedPlan.THRESHOLD})verify(dir.resolve("steps-"+n),n);
            verifyFeeOnlyReceipt(dir.resolve("history"));
        } finally { try(var files=Files.walk(dir)){for(Path x:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(x);} }
        System.out.println("Terrain drift: exact full mode, new-block protection, skipped clears/solids, waived fee, restart accounting, history passed.");
    }

    private static Class<?> job()throws Exception{return Class.forName(RealtyBuild.class.getName()+"$Job");}
    private static Object newJob(List<RealtyBuild.Step> steps)throws Exception{
        var ctor=job().getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class);
        ctor.setAccessible(true);
        long total=steps.stream().mapToLong(RealtyBuild.Step::cost).sum();
        return ctor.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,false,total,steps,"Terrain",1L,100L,true,true,new RealtyPlacementRange(new BlockPos(32,64,32),200),0L,true);
    }
    private static void verify(Path file,int n)throws Exception{
        Class<?> job=job(),store=Class.forName(RealtyBuild.class.getName()+"$Store");
        var read=store.getDeclaredConstructor(Path.class);read.setAccessible(true);
        var save=m(store,"write",job);var saved=f(store,"job");
        var satisfy=m(job,"trySatisfyExisting",RealtyBuild.Step.class,BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
        var waiver=m(job,"eligibleWaivedBreak",RealtyBuild.Step.class);
        var actualWaiver=m(job,"mayWaiveBreak",RealtyBuild.Step.class,BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
        var advance=m(job,"advance",boolean.class);var order=m(job,"order",String.class);
        var prove=m(job,"proveFirstPlacement",int.class,BlockState.class);
        var air=Blocks.AIR.defaultBlockState();var cave=Blocks.CAVE_AIR.defaultBlockState();
        var dirt=Blocks.DIRT.defaultBlockState();var grass=Blocks.GRASS_BLOCK.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();
        var steps=new ArrayList<RealtyBuild.Step>();
        for(int i=0;i<n;i++){
            var before=i==0||i==1?dirt:i==3?grass:air;
            var target=i==0?air:i==2?grass:stone;
            long fee=i==0||i==1||i==3?10:0;
            long cost=i==0?10:101+fee;
            steps.add(new RealtyBuild.Step(new BlockPos(i%73,64,i/73),before,target,cost,fee));
        }
        long total=steps.stream().mapToLong(RealtyBuild.Step::cost).sum();
        var j=newJob(steps);
        check(!(boolean)satisfy.invoke(j,steps.get(1),air,false,NONE),"cannot skip a different cursor");
        for(var receipt:RealtyInventoryMaterials.PlacementReceipt.values())if(receipt!=NONE)
            check(!(boolean)satisfy.invoke(j,steps.get(0),air,false,receipt),"paid or disputed receipt never free");
        check(!(boolean)satisfy.invoke(j,steps.get(0),air,true,NONE),"entity prevents free satisfaction");
        var clearFlow=(n<100?Blocks.WATER:Blocks.LAVA).defaultBlockState().setValue(LiquidBlock.LEVEL,8);
        check(!(boolean)satisfy.invoke(j,steps.get(0),Blocks.WATER.defaultBlockState(),false,NONE),"source cannot satisfy clear");
        check((boolean)satisfy.invoke(j,steps.get(0),clearFlow,false,NONE),"already absent solid is unbilled even with transient flow");
        check((boolean)actualWaiver.invoke(j,steps.get(1),clearFlow,false,NONE),"moving liquid safely waives absent solid fee");
        check((boolean)actualWaiver.invoke(j,steps.get(1),cave,false,NONE),"air waiver unchanged");
        for(var obstacle:List.of(Blocks.WATER.defaultBlockState(),Blocks.LAVA.defaultBlockState(),Blocks.COBBLESTONE.defaultBlockState(),Blocks.OBSIDIAN.defaultBlockState(),dirt))
            check(!(boolean)actualWaiver.invoke(j,steps.get(1),obstacle,false,NONE),"source or new solid cannot waive");
        check(!(boolean)actualWaiver.invoke(j,steps.get(1),clearFlow,true,NONE),"entity prevents waiver");
        for(var receipt:RealtyInventoryMaterials.PlacementReceipt.values())if(receipt!=NONE)
            check(!(boolean)actualWaiver.invoke(j,steps.get(1),clearFlow,false,receipt),"paid or disputed receipt prevents waiver");
        check((int)m(job,"remainingSolids").invoke(j)==n-1,"skipped clear does not consume solid count");
        check((boolean)waiver.invoke(j,steps.get(1)),"removal waiver eligible");
        advance.invoke(j,true); // represent an actually observed successful target placement, no break
        check((int)m(job,"placedSolids").invoke(j)==1,"one real placement");
        check((boolean)satisfy.invoke(j,steps.get(2),grass,false,NONE),"already desired ordinary solid is unbilled");
        check((int)m(job,"remainingSolids").invoke(j)==n-3,"processed satisfied solids leave no further work");
        check(!(boolean)prove.invoke(j,2,grass),"no first-fee proof for free step");
        check(RealtyBuild.safeTerrainBeforeMatches(steps.get(3),dirt,false,true),"grass naturally became dirt");
        advance.invoke(j,false);
        var partial=(RealtyBuild.Order)order.invoke(j,"cancelled");
        check(partial.spent()==212 && partial.placed()==2 && partial.clearsDone()==0 && partial.spentReplacement()==10,"before reload exact cost");
        var writer=read.newInstance(file);save.invoke(writer,j);
        var tag=NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.create(256L*1024*1024));
        check(tag.getIntOr("version",0)==17 && BitSet.valueOf(PortNbt.longArray(tag,"satisfiedExisting")).cardinality()==2
                && BitSet.valueOf(PortNbt.longArray(tag,"waivedBreak")).equals(BitSet.valueOf(new long[]{2L})),"explicit v17 identities");
        j=saved.get(read.newInstance(file));check(j!=null,"reload actual prefix");
        var restored=(RealtyBuild.Order)order.invoke(j,"cancelled");check(restored.equals(partial),"no double refund or fee on reload");
        check(!(boolean)satisfy.invoke(j,steps.get(4),stone,false,NONE),"restored matching target remains disputed rather than free");
        check(!(boolean)actualWaiver.invoke(j,steps.get(1),clearFlow,false,NONE),"restored manifest does not infer a new waived break");
        while(f(job,"cursor").getInt(j)<n)advance.invoke(j,false);
        save.invoke(writer,j);
        for(int pass=0;pass<2;pass++){
            var disk=read.newInstance(file);j=saved.get(disk);check(j!=null,"repeat reload");
            var terminal=(RealtyBuild.Order)order.invoke(j,"completed_partial");
            check(terminal.placed()==n-2 && terminal.clearsDone()==0 && terminal.spentReplacement()==10
                    && terminal.refund()==121 && terminal.spent()==total-121 && terminal.charged()==terminal.spent()+terminal.refund(),"terminal true paid count and exact refund");
            save.invoke(disk,j);
        }
        var good=NbtIo.readCompressed(file,net.minecraft.nbt.NbtAccounter.create(256L*1024*1024));
        var wrong=good.copy();wrong.putLongArray("waivedBreak",new long[]{3L});NbtIo.writeCompressed(wrong,file);
        check(saved.get(read.newInstance(file))==null,"cannot use same cell as a waiver and an external satisfaction");
        wrong=good.copy();wrong.putInt("version",wrong.getIntOr("terrainBase",0));NbtIo.writeCompressed(wrong,file);
        check(saved.get(read.newInstance(file))==null,"unversioned terrain data rejected");
    }
    private static void verifyFeeOnlyReceipt(Path dir)throws Exception{
        var target=new RealtyBuild.Step(BlockPos.ZERO,Blocks.DIRT.defaultBlockState(),Blocks.STONE.defaultBlockState(),111,10);
        Object j=newJob(List.of(target));
        m(job(),"advance",boolean.class).invoke(j,true);
        var terminal=(RealtyBuild.Order)m(job(),"order",String.class).invoke(j,"completed");
        check(terminal.placed()==1 && terminal.spent()==101 && terminal.refund()==10,"completed with unperformed break fee refunded");
        UUID owner=UUID.randomUUID();
        var history=RealtyOrderHistory.open(dir,owner);
        history.record(terminal,null,List.of());
        check(RealtyOrderHistory.open(dir,owner).find(terminal.id()).equals(terminal),"fee-only refund survives history reload");
    }
}


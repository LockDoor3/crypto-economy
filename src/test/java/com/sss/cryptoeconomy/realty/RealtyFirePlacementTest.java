
package com.sss.cryptoeconomy.realty;

import java.lang.reflect.*;
import java.math.BigInteger;
import java.nio.file.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;

public final class RealtyFirePlacementTest {
    private static int checks;
    private static void must(boolean v,String why){checks++;if(!v)throw new AssertionError(why);}
    private static Field f(Class<?> c,String s)throws Exception{var v=c.getDeclaredField(s);v.setAccessible(true);return v;}
    private static Method m(Class<?> c,String s,Class<?>... t)throws Exception{var v=c.getDeclaredMethod(s,t);v.setAccessible(true);return v;}
    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        var fire=Blocks.FIRE.defaultBlockState();var soul=Blocks.SOUL_FIRE.defaultBlockState();var air=Blocks.AIR.defaultBlockState();
        var lava=Blocks.LAVA.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();
        var cells=new ArrayList<LitematicReader.Cell>();
        for(var block:List.of(Blocks.FIRE,Blocks.SOUL_FIRE))for(var state:block.getStateDefinition().getPossibleStates()){
            must(!RealtyTechnicalBlocks.unsupportedOutput(state)&&!RealtyTechnicalBlocks.omitImportedOutput(state),"fire is legitimate output");
            var material=RealtyBlockMaterial.of(state);
            must(material.first()==Items.FLINT_AND_STEEL&&material.second()==null&&material.special(),"construction-only research item");
            for(BigInteger price:Arrays.asList(null,BigInteger.ZERO,BigInteger.ONE,BigInteger.valueOf(99999)))
                must(material.price((i,n)->price,7).equals(BigInteger.valueOf(7)),"fixed independent fire material price");
            var learned=new HashSet<net.minecraft.world.item.Item>();material.addResearchItems(learned);
            must(learned.equals(Set.of(Items.FLINT_AND_STEEL))&&RealtyInventoryMaterials.item(state)==null,"no inventory fallback / durability");
            must(RealtyBuild.placementStage(state)>RealtyBuild.placementStage(Blocks.KELP.defaultBlockState()),"fire last");
            must(RealtyBuild.placementMatches(state,block.defaultBlockState()),"native volatile fire states only");
            must(!RealtyBuild.placementMatches(state,block==Blocks.FIRE?soul:fire),"ordinary and soul separate");
            must(!RealtyBuild.placementMatches(state,lava)&&!RealtyBuild.placementMatches(state,air),"other blocks not fire");
            cells.add(new LitematicReader.Cell(new BlockPos(cells.size()%100,1,cells.size()/100),state));
        }
        must(RealtyFirePlacement.supports(fire).length==6&&Arrays.equals(RealtyFirePlacement.supports(soul),new Direction[]{Direction.DOWN}),"all native alternative sides vs soul floor");
        var flame=new RealtyBuild.Step(new BlockPos(0,1,0),air,fire,101,0);
        var supports=new ArrayList<RealtyBuild.Step>();supports.add(flame);
        for(var direction:Direction.values())supports.add(new RealtyBuild.Step(flame.pos().relative(direction),air,stone,100,0));
        var index=RealtyAttachmentSupport.Index.build(RealtyPackedPlan.fromSorted(supports));
        for(var direction:Direction.values())must(index.plannedIndex(flame.pos().relative(direction))>=0,"packed support candidate indexed "+direction);
        for(var row:supports.subList(1,supports.size()))must(RealtyDependencyOrder.depends(flame,row),"only adjacent alternative is a possible durable dependency");
        must(RealtyPlacementData.materialItem(fire)==Items.FLINT_AND_STEEL&&RealtyPlacementData.materialItem(soul)==Items.FLINT_AND_STEEL,"both material icons use the actual ignition tool");
        var bp=new LitematicReader.Blueprint("All fire states",cells);
        var estimate=RealtyQuote.catalogMaterials(bp).estimate((i,n)->null);
        must(estimate.complete()&&estimate.knownCents().longValueExact()==cells.size(),"catalog exact cents");
        must(RealtyPaletteRows.summarize(bp).values().stream().mapToLong(g->g.price((i,n)->null)).sum()==cells.size(),"material rows exact cents");
        must(RealtyBuild.researchItems(cells).equals(Set.of(Items.FLINT_AND_STEEL)),"only one research key");
        var quote=RealtyQuote.calculateInventoryDetailed(cells,100,(i,n)->BigInteger.valueOf(999));
        must(quote.quote().materials()==cells.size()&&quote.quote().labor()==100L*cells.size()&&quote.quote().stockBlocks().isEmpty(),"quote one cent per flame, plus labor");
        must(quote.cellCents().size()==cells.size()&&quote.cellCents().values().stream().allMatch(c->c==101L),"frozen exact cell allocations");
        var wired=RealtyGridTransfer.decode(RealtyGridTransfer.encode(bp,RealtyLimits.DEFAULT),"All fire states",RealtyLimits.DEFAULT);
        must(wired.cells().equals(bp.cells()),"native fire survives wire");
        var jobType=Class.forName(RealtyBuild.class.getName()+"$Job");
        var storeType=Class.forName(RealtyBuild.class.getName()+"$Store");
        var ctor=jobType.getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class);ctor.setAccessible(true);
        var storeCtor=storeType.getDeclaredConstructor(Path.class);storeCtor.setAccessible(true);
        var trySkip=m(jobType,"trySatisfyExisting",RealtyBuild.Step.class,BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
        var order=m(jobType,"order",String.class);
        var write=m(storeType,"write",jobType);
        var step=new RealtyBuild.Step(new BlockPos(0,1,0),air,fire,101,0);
        var job=ctor.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,false,101L,List.of(step),"Fire",1L,100L,false,true,new RealtyPlacementRange(BlockPos.ZERO,200),0L,true);
        var none=RealtyInventoryMaterials.PlacementReceipt.NONE;
        must(!(boolean)trySkip.invoke(job,step,soul,false,none),"never satisfy wrong flame");
        must(!(boolean)trySkip.invoke(job,step,fire,true,none),"device preserved");
        for(var receipt:RealtyInventoryMaterials.PlacementReceipt.values())if(receipt!=none)
            must(!(boolean)trySkip.invoke(job,step,fire,false,receipt),"paid / uncertain receipt rejected");
        f(jobType,"research").set(job,RealtyResearchQueue.grouped(1,Map.of(Blocks.FIRE,1)));
        must(!(boolean)trySkip.invoke(job,step,fire,false,none),"locked flame cannot advance cursor before research");
        f(jobType,"research").set(job,RealtyResearchQueue.EMPTY);
        must((boolean)trySkip.invoke(job,step,fire.setValue(FireBlock.AGE,3),false,none),"natural flame already satisfies exact unbilled normal step");

        // A full-mode cell may become satisfied by the world before its research group is released.
        // Advancing it early would write a cursor that RealtyResearchQueue.load correctly rejects.
        var ordinary=new RealtyBuild.Step(new BlockPos(0,1,1),air,stone,101,0);
        var fullJob=ctor.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,false,101L,List.of(ordinary),"Locked ordinary",1L,100L,true,true,new RealtyPlacementRange(BlockPos.ZERO,200),0L,true);
        var locked=RealtyResearchQueue.grouped(1,Map.of(Blocks.STONE,1));
        f(jobType,"research").set(fullJob,locked);
        must(!(boolean)trySkip.invoke(fullJob,ordinary,stone,false,none),"locked ordinary full-mode cell cannot advance");
        must(f(jobType,"cursor").getInt(fullJob)==0,"locked prefix unchanged");
        f(jobType,"research").set(fullJob,locked.release(block->true));
        must((boolean)trySkip.invoke(fullJob,ordinary,stone,false,none),"released full-mode cell already satisfied without charge");
       

        var caveStep=new RealtyBuild.Step(ordinary.pos(),Blocks.CAVE_AIR.defaultBlockState(),stone,101,0);
        var caveJob=ctor.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,false,101L,List.of(caveStep),"Cave",1L,100L,false,true,new RealtyPlacementRange(BlockPos.ZERO,200),0L,true);
        var flowGate=m(jobType,"mayPlaceIntoFlow",RealtyBuild.Step.class,BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
        for(var liquid:List.of(Blocks.WATER,Blocks.LAVA)){
            for(int i=1;i<=15;i++){
                var moving=liquid.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,i);
                must((boolean)flowGate.invoke(caveJob,caveStep,moving,false,none),"cave water/lava flow is ephemeral");
                must(!(boolean)flowGate.invoke(caveJob,caveStep,moving,true,none),"unexpected device disallows flow displacement");
                for(var receipt:RealtyInventoryMaterials.PlacementReceipt.values())if(receipt!=none)
                    must(!(boolean)flowGate.invoke(caveJob,caveStep,moving,false,receipt),"no cave receipt inference");
            }
            must(!(boolean)flowGate.invoke(caveJob,caveStep,liquid.defaultBlockState(),false,none),"cave source still protected");
        }
        must((boolean)flowGate.invoke(caveJob,caveStep,air,false,none),"flow drained to ordinary air");
        must(!(boolean)flowGate.invoke(caveJob,caveStep,Blocks.VOID_AIR.defaultBlockState(),false,none),"world boundary is not approved terrain");
        must(!(boolean)m(jobType,"intoConfirmedAir",RealtyBuild.Step.class).invoke(caveJob,caveStep),"no broader no-work or paid proof");
        var dir=Files.createTempDirectory("realty-fire-test");
        try{

            var ordinaryPath=dir.resolve("ordinary.dat");var ordinaryStore=storeCtor.newInstance(ordinaryPath);write.invoke(ordinaryStore,fullJob);
            ordinaryStore=storeCtor.newInstance(ordinaryPath);var ordinaryReload=f(storeType,"job").get(ordinaryStore);
            must(f(storeType,"healthy").getBoolean(ordinaryStore)&&ordinaryReload!=null,"released ordinary cell reloads");
            var settled=(RealtyBuild.Order)order.invoke(ordinaryReload,"cancelled");
            must(settled.placed()==0&&settled.spent()==0&&settled.refund()==101,"no false paid work before or after restart");
            var path=dir.resolve("order.dat");var store=storeCtor.newInstance(path);write.invoke(store,job);
            store=storeCtor.newInstance(path);must(f(storeType,"healthy").getBoolean(store),"valid checkpoint");
            var restored=f(storeType,"job").get(store);must(restored!=null&&f(jobType,"cursor").getInt(restored)==1,"saved skip survives reload");
            var bill=(RealtyBuild.Order)order.invoke(restored,"cancelled");
            must(bill.spent()==0&&bill.refund()==101&&bill.placed()==0,"no false labor/ignition charge");
        }finally{try(var files=Files.list(dir)){for(var q:files.toList())Files.delete(q);}Files.delete(dir);}
        System.out.println("RealtyFirePlacementTest PASS: "+checks+" checks; all native flame states, fixed cents, wire, research identity, dependency and exact durable accounting.");
    }
}

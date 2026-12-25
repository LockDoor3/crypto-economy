package com.sss.cryptoeconomy.realty;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;

/** Runs both actual eager and sliced/packed server scans on a native isolated world. */
public final class RealtyTransientWaterPolicyTest {
    private static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static Field field(Class<?> type,String name)throws Exception{var f=type.getDeclaredField(name);f.setAccessible(true);return f;}
    private static Method method(Class<?> type,String name,Class<?>... params)throws Exception{var m=type.getDeclaredMethod(name,params);m.setAccessible(true);return m;}
    private static RealtyBuild.Preflight[] both(MinecraftServer server,ServerPlayer p,RealtyBuild.Offer offer,BlockPos origin,List<LitematicReader.Cell> targets,boolean replace,boolean full,List<BlockPos> clear){
        var eager=RealtyBuild.preflight(p,offer,origin,targets,RealtySpeed.NORMAL,replace,full,clear);
        var future=RealtyLargePreflight.quote(p,offer,origin,targets,RealtySpeed.NORMAL,replace,full,clear,()->true);
        for(int i=0;i<200&&!future.isDone();i++)RealtyLargePreflight.tick(server);
        must(future.isDone(),"Sliced scan completed");var packed=future.join();
        must(eager.blocked()==packed.blocked()&&(!eager.blocked()||Objects.equals(eager.blocker()==null?null:eager.blocker().reason(),packed.blocker()==null?null:packed.blocker().reason())),"Eager/large scan reason parity: "+eager+" / "+packed);
        if(!eager.blocked())must(eager.quote().equals(packed.quote()),"Eager/large exact quote parity: "+eager.quote()+" / "+packed.quote());
        return new RealtyBuild.Preflight[]{eager,packed};
    }
    @SuppressWarnings("unchecked") public static void nativeRun(MinecraftServer server)throws Exception{
        var level=server.overworld();var origin=new BlockPos(0,80,0);var pos=origin.offset(2,0,2);var clearance=origin.offset(3,0,2);
        level.setChunkForced(0,0,true);level.getChunkAt(pos);
        var player=net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"WaterPolicyFixture"));player.setPos(origin.getX()+.5,origin.getY(),origin.getZ()+.5);
        // Register just the fixture principal in the isolated PlayerList lookup; do not bypass the production admission logic.
        var players=(Map<UUID,ServerPlayer>)field(net.minecraft.server.players.PlayerList.class,"playersByUUID").get(server.getPlayerList());players.put(player.getUUID(),player);
        var offers=(Map<ServerPlayer,RealtyBuild.Offer>)field(RealtyBuild.class,"OFFERS").get(null);
        var ctor=RealtyBuild.Offer.class.getDeclaredConstructor(RealtyPlacementRange.class,ResourceKey.class,RealtyLimits.class,RealtyLabor.class,Vec3.class);ctor.setAccessible(true);
        var offer=ctor.newInstance(new RealtyPlacementRange(origin,200),level.dimension(),RealtyLimits.snapshot(),RealtyLabor.forOriginalBlocks(2),player.position());offers.put(player,offer);
        int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
        var air=Blocks.AIR.defaultBlockState();var source=Blocks.WATER.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();var lava=Blocks.LAVA.defaultBlockState();
        var wet=Blocks.QUARTZ_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);var chest=Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
        var target=List.of(new LitematicReader.Cell(pos,stone));var wetTarget=List.of(new LitematicReader.Cell(pos,wet));
        try{
            must(RealtyBuild.currentOffer(player,offer),"Actual registered native test principal and bound offer");
            // Every flowing level of water/lava (including falling) has exact zero-fee consent as air.
            level.setBlock(pos,air,flags);var airQuote=both(server,player,offer,origin,target,false,false,List.of())[0].quote();
            int checks=0;
            for(var liquid:List.of(source,lava))for(int n=1;n<=15;n++){
                level.setBlock(pos,air,flags);
                var flow=liquid.setValue(LiquidBlock.LEVEL,n);level.setBlock(pos,flow,flags);
                for(int mode=0;mode<3;mode++){
                    boolean replace=mode==1,full=mode==2;
                    var result=both(server,player,offer,origin,target,replace,full,List.of())[0];var q=result.quote();
                    must(!result.blocked()&&q.materials()==airQuote.materials()&&q.labor()==airQuote.labor()&&q.replacement()==0&&q.blocks()==1,"Flow is a paid target and not a demolition fee: "+n+"/"+mode);
                    if(replace||full)must(q.confirmedSite().size()==1&&q.confirmedSite().getFirst().before().isAir(),"Confirmed frozen flow normalized to AIR");checks++;
                }
            }
            for(var liquid:List.of(source,lava)){
                level.setBlock(pos,air,flags);level.setBlock(pos,liquid,flags);
                must(both(server,player,offer,origin,target,false,false,List.of())[0].blocked(),"Default source obstruction for dry target");
                var replace=both(server,player,offer,origin,target,true,false,List.of())[0];var full=both(server,player,offer,origin,target,false,true,List.of())[0];
                must(!replace.blocked()&&replace.quote().replacement()==0&&replace.quote().confirmedSite().getFirst().before()==liquid,"Explicit ordinary replacement confirms exact source");
                must(!full.blocked()&&full.quote().replacement()==RealtyQuote.REPLACEMENT_CENTS&&full.quote().confirmedSite().getFirst().before()==liquid,"Full demolition confirms exact source with 10-cent fee");
                if(liquid==lava)must(both(server,player,offer,origin,wetTarget,false,false,List.of())[0].blocked(),"Waterlogging cannot authorize source lava");
            }
            level.setBlock(pos,air,flags);level.setBlock(pos,source,flags);
            var wetQuote=both(server,player,offer,origin,wetTarget,false,true,List.of())[0];must(!wetQuote.blocked()&&wetQuote.quote().replacement()==0&&wetQuote.quote().confirmedSite().getFirst().before().isAir(),"Waterlogged target embeds and retains the source without destruction fee");
            must(!both(server,player,offer,origin,wetTarget,false,false,List.of())[0].blocked(),"Default source retaining target allowed");
            for(var liquid:List.of(source,lava)){
                level.setBlock(pos,air,flags);level.setBlock(pos,liquid.setValue(LiquidBlock.LEVEL,3),flags);
                var quotedFlow=both(server,player,offer,origin,target,false,true,List.of())[0].quote();
                level.setBlock(pos,air,flags);var quotedAir=both(server,player,offer,origin,target,false,true,List.of())[0].quote();
                must(quotedFlow.equals(quotedAir),"Flow vanishing before confirmation does not alter terms");
                level.setBlock(pos,liquid,flags);var newlySource=both(server,player,offer,origin,target,false,true,List.of())[0].quote();
                must(!RealtyBuild.sameConfirmedSite(quotedFlow.confirmedSite(),newlySource.confirmedSite())&&!quotedFlow.equals(newlySource),"Source appearing after AIR/flow consent requires new quote/permission");
                level.setBlock(pos,air,flags);level.setBlock(clearance,air,flags);level.setBlock(clearance,liquid.setValue(LiquidBlock.LEVEL,5),flags);
                var flowClear=both(server,player,offer,origin,target,false,true,List.of(clearance))[0].quote();
                must(flowClear.blocks()==1&&flowClear.cleared()==0&&flowClear.replacement()==0&&flowClear.confirmedSite().size()==1,"Explicit AIR does not clear ephemeral liquid or invent a paid action");
                level.setBlock(clearance,liquid,flags);var sourceClear=both(server,player,offer,origin,target,false,true,List.of(clearance))[0].quote();
                must(sourceClear.blocks()==2&&sourceClear.cleared()==1&&sourceClear.replacement()==10,"Full demolition explicitly clears source with 10-cent fee");
                level.setBlock(clearance,air,flags);
                // New plans cannot inject manually placed flows even if client bypasses the file importer.
                var forged=List.of(new LitematicReader.Cell(pos,liquid.setValue(LiquidBlock.LEVEL,8)));
                must(both(server,player,offer,origin,forged,false,false,List.of())[0].blocked(),"Unimported moving liquid placement refused server-side");
                must(RealtyBuild.quotedPlacementBefore(liquid.setValue(LiquidBlock.LEVEL,2),stone,true)!=air,"Unexpected block entity in transient fluid protects it");
            }
            for(var obstacle:List.of(lava,stone,chest,wet,Blocks.OBSIDIAN.defaultBlockState(),Blocks.COBBLESTONE.defaultBlockState())){
                level.setBlock(pos,air,flags);level.setBlock(pos,obstacle,flags);
                must(both(server,player,offer,origin,List.of(new LitematicReader.Cell(pos,Blocks.DIRT.defaultBlockState())),false,false,List.of())[0].blocked(),"No exception for real source, solid, embedded water or container: "+obstacle);
            }
            must(RealtyBuild.quotedPlacementBefore(source,chest,false)==source,"No source exception to build waterlogged container");
            // Verify the exact runtime job gate, budget and actual native paid placement, not an already-satisfied skip.
            Class<?> type=Class.forName(RealtyBuild.class.getName()+"$Job");
            var constructor=type.getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class,RealtySpeed.class);constructor.setAccessible(true);
            long cost=airQuote.materials()+airQuote.labor();var step=new RealtyBuild.Step(pos,air,stone,cost,0);
            var runtime=method(type,"mayPlaceIntoFlow",RealtyBuild.Step.class,BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
            var embed=method(type,"mayEmbedWaterSource",RealtyBuild.Step.class,BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
            var none=RealtyInventoryMaterials.PlacementReceipt.NONE;
            var satisfy=method(type,"trySatisfyExisting",RealtyBuild.Step.class,BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
            for(var liquid:List.of(source,lava)){
                var flow=liquid.setValue(LiquidBlock.LEVEL,7);
                var job=constructor.newInstance(UUID.randomUUID(),player.getUUID(),Level.OVERWORLD,false,cost,List.of(step),"Flow policy",System.currentTimeMillis(),RealtySpeed.NORMAL.cents(),false,true,new RealtyPlacementRange(origin,200),0L,true,RealtySpeed.NORMAL);
                must((boolean)runtime.invoke(job,step,flow,false,none),"Frozen AIR accepts moving liquid at execution");
                must(!(boolean)runtime.invoke(job,step,liquid,false,none)&&!(boolean)embed.invoke(job,step,liquid,false,none)&&!RealtyBuild.frozenBeforeMatches(air,liquid,true),"Source after flow/air quote pauses a dry order");
                must(!(boolean)runtime.invoke(job,step,chest,true,none),"Actual device cannot enter flow branch");
                for(var receipt:RealtyInventoryMaterials.PlacementReceipt.values())if(receipt!=none)must(!(boolean)runtime.invoke(job,step,flow,false,receipt),"No paid/ambiguous receipt repeat");
                level.setBlock(pos,air,flags);level.setBlock(pos,flow,flags);
                must(!RealtyBuild.paidPlacementVisible(stone,flow,false),"Flow is not proof of paid target");
                must(level.setBlock(pos,stone,flags)&&level.getBlockState(pos)==stone,"Actual native displacement and exact target placement");
                method(type,"advance").invoke(job);
                var order=(RealtyBuild.Order)method(type,"order",String.class).invoke(job,"completed");
                must(order.spent()==cost&&order.placed()==1&&order.refund()==0,"One actual paid target, exact budget");
                // A previously quoted ordinary block has already vanished; don't remove or bill an ephemeral flow.
                var clearStep=new RealtyBuild.Step(clearance,stone,air,10L,10L);
                var clearJob=constructor.newInstance(UUID.randomUUID(),player.getUUID(),Level.OVERWORLD,false,10L,List.of(clearStep),"Flow clear",System.currentTimeMillis(),RealtySpeed.NORMAL.cents(),true,true,new RealtyPlacementRange(origin,200),0L,true,RealtySpeed.NORMAL);
                level.setBlock(clearance,air,flags);level.setBlock(clearance,flow,flags);
                must(!(boolean)satisfy.invoke(clearJob,clearStep,liquid,false,none),"Source cannot satisfy clear");
                must(!(boolean)satisfy.invoke(clearJob,clearStep,flow,true,none),"Entity cannot satisfy clear");
                for(var receipt:RealtyInventoryMaterials.PlacementReceipt.values())if(receipt!=none)
                    must(!(boolean)satisfy.invoke(clearJob,clearStep,flow,false,receipt),"Paid/ambiguous clear protected");
                must((boolean)satisfy.invoke(clearJob,clearStep,level.getBlockState(clearance),false,none),"Exact full clear already satisfied by transient fluid");
                var skipped=(RealtyBuild.Order)method(type,"order",String.class).invoke(clearJob,"completed_partial");
                must(skipped.spent()==0&&skipped.refund()==10&&skipped.clearsDone()==0&&level.getBlockState(clearance)==flow,"No false charge/clear, flow remains untouched");
                level.setBlock(clearance,air,flags);level.setBlock(pos,air,flags);
            }
            // Real enclosed 5x5x2 pool: finish source phase first, let vanilla generate sources
            // in the plant cells, then place the exact plant states bottom-up without destroying water.
            var tank=origin.offset(7,4,7);
            for(int y=-1;y<2;y++)for(int x=-1;x<=5;x++)for(int z=-1;z<=5;z++){
                var spot=tank.offset(x,y,z);
                boolean rim=y==-1||x==-1||z==-1||x==5||z==5;
                level.setBlock(spot,rim?stone:air,flags);
            }
            var lower=tank.offset(1,0,1);var upper=lower.above();
            var tallLower=tank.offset(3,0,3);var tallUpper=tallLower.above();
            var kelp=Blocks.KELP.defaultBlockState();var kelpBody=Blocks.KELP_PLANT.defaultBlockState();
            var grass=Blocks.SEAGRASS.defaultBlockState();
            var tallLow=Blocks.TALL_SEAGRASS.defaultBlockState().setValue(net.minecraft.world.level.block.DoublePlantBlock.HALF,
                    net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER);
            var tallHigh=tallLow.setValue(net.minecraft.world.level.block.DoublePlantBlock.HALF,
                    net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER);
            var vegetation=Map.of(lower,kelpBody,upper,kelp,tallLower,tallLow,tallUpper,tallHigh,tank.offset(2,0,2),grass);
            var cellPlan=new ArrayList<LitematicReader.Cell>();
            for(int y=0;y<2;y++)for(int x=0;x<5;x++)for(int z=0;z<5;z++){
                var spot=tank.offset(x,y,z);
                cellPlan.add(new LitematicReader.Cell(spot,vegetation.getOrDefault(spot,source)));
            }
            var ordered=cellPlan.stream().sorted(Comparator.comparingInt((LitematicReader.Cell c)->RealtyBuild.placementStage(c.state()))
                    .thenComparingInt(c->c.pos().getY()).thenComparingLong(c->c.pos().asLong())).toList();
            must(RealtyBuild.placementStage(stone)<RealtyBuild.placementStage(source),"Dry supports before basin");
            must(ordered.subList(0,45).stream().allMatch(c->c.state()==source)
                  && ordered.subList(45,50).stream().allMatch(c->RealtyBuild.aquaticPlant(c.state())),"All source water before any kelp/seagrass");
            must(ordered.indexOf(new LitematicReader.Cell(lower,kelpBody))<ordered.indexOf(new LitematicReader.Cell(upper,kelp))
                  &&ordered.indexOf(new LitematicReader.Cell(tallLower,tallLow))<ordered.indexOf(new LitematicReader.Cell(tallUpper,tallHigh)),"Bottom-up plant pairs");
            // Preflight measures all frozen AIR and prices each unchanged original target.
            var basinQuote=both(server,player,offer,origin,ordered,false,true,List.of())[0];
            must(!basinQuote.blocked()&&basinQuote.quote().blocks()==50&&basinQuote.quote().replacement()==0,"Exact initial pool plan, no extra demolition");
            // Tall seagrass currently has no priceable item in Realty. Keep that existing rule
            // untouched; exercise its native pair geometry under explicit synthetic frozen terms.
            var pricedCells=ordered.stream().filter(c->!c.state().is(Blocks.TALL_SEAGRASS)).toList();
            var exact=RealtyQuote.calculateDetailed(pricedCells,RealtySpeed.NORMAL.cents(),
                    (item,count)->com.sss.cryptoeconomy.ShopMaterialPrice.realtyCents(server,item,count));
            must(exact.quote().unavailable().isEmpty(),"Ordinary pool aquatic prices: "+exact.quote().unavailable());
            // Exercise the real large-plan packed sort and frozen costs, not just its comparator.
            // Reversed input deliberately does not follow stage/Y order.
            var largeFuture=RealtyLargePreflight.quote(player,offer,origin,pricedCells.reversed(),RealtySpeed.NORMAL,false,true,List.of(),()->true);
            var queues=(Map<MinecraftServer,ArrayDeque<?>>)field(RealtyLargePreflight.class,"QUEUES").get(null);
            var scan=queues.get(server).getLast();
            for(int i=0;i<200&&!largeFuture.isDone();i++)RealtyLargePreflight.tick(server);
            must(largeFuture.isDone()&&!largeFuture.join().blocked()&&largeFuture.join().quote().unavailable().isEmpty(),"Actual packed quote accepts the priced pool");
            var packed=(RealtyPackedPlan)method(scan.getClass(),"makePlan",RealtyQuote.Quote.class).invoke(scan,largeFuture.join().quote());
            must(packed.size()==pricedCells.size(),"Packed pool count");
            for(int i=0;i<packed.size();i++){
                var c=pricedCells.get(i);var stepPacked=packed.get(i);
                must(stepPacked.pos().equals(c.pos())&&stepPacked.after()==c.state()&&stepPacked.cost()==exact.cellCents().get(c.pos()),
                      "Packed stage 4, Y order, and frozen price exactly match eager plan at "+i);
            }

            var poolSteps=new ArrayList<RealtyBuild.Step>();long poolCost=0;
            for(var c:ordered){
                long cents=c.state().is(Blocks.TALL_SEAGRASS)?RealtySpeed.NORMAL.cents()+1L:exact.cellCents().get(c.pos());
                poolSteps.add(new RealtyBuild.Step(c.pos(),air,c.state(),cents,0));poolCost+=cents;
            }
            var poolJob=constructor.newInstance(UUID.randomUUID(),player.getUUID(),Level.OVERWORLD,false,poolCost,poolSteps,"Aquatic phase",System.currentTimeMillis(),RealtySpeed.NORMAL.cents(),false,true,new RealtyPlacementRange(origin,200),0L,true,RealtySpeed.NORMAL);
            var advance=method(type,"advance");
            for(var cell:poolSteps.subList(0,45)){
                must(level.setBlock(cell.pos(),source,flags),"Actual native water phase placement");
                must(RealtyBuild.waterSource(level.getBlockState(cell.pos())),"Ordinary source actually placed");
                advance.invoke(poolJob);
            }
            // In an isolated native world without a real player, directly drive vanilla's exact
            // scheduled FluidState tick callback; this reproduces normal source generation.
            for(int pass=0;pass<8;pass++)for(var c:ordered){
                var actual=level.getBlockState(c.pos());
                if(!actual.getFluidState().isEmpty())actual.getFluidState().tick(level,c.pos(),actual);
            }
            int regenerated=0;
            for(var stepPlant:poolSteps.subList(45,50)){
                var actual=level.getBlockState(stepPlant.pos());
                must(RealtyBuild.waterSource(actual),"Vanilla has naturally established a source at "+stepPlant.pos()+": "+actual);
                regenerated++;
                must((boolean)embed.invoke(poolJob,stepPlant,actual,false,none),"Frozen AIR permits only retaining source beneath wet plant");
                var wetResult=both(server,player,offer,origin,List.of(new LitematicReader.Cell(stepPlant.pos(),stepPlant.after())),false,true,List.of())[0];
                must(!wetResult.blocked()&&wetResult.quote().replacement()==0,"Native preflight retains source and charges no demolition");
                must(!RealtyBuild.paidPlacementVisible(stepPlant.after(),actual,false),"Existing source not proof of paid plant");
                must(!(boolean)embed.invoke(poolJob,stepPlant,lava,false,none)
                      && !(boolean)embed.invoke(poolJob,stepPlant,actual,true,none),"Lava/device protected for plants");
                for(var receipt:RealtyInventoryMaterials.PlacementReceipt.values())if(receipt!=none)
                    must(!(boolean)embed.invoke(poolJob,stepPlant,actual,false,receipt),"No paid/ambiguous receipt repeat for plants");
                must(level.setBlock(stepPlant.pos(),stepPlant.after(),flags),"Actual native aquatic placement "+stepPlant.after());
                must(level.getBlockState(stepPlant.pos()).getFluidState().isSourceOfType(net.minecraft.world.level.material.Fluids.WATER),"Plant still contains exact source");
                advance.invoke(poolJob);
            }
            for(int pass=0;pass<4;pass++)for(var c:ordered){
                var actual=level.getBlockState(c.pos());actual.getFluidState().tick(level,c.pos(),actual);
            }
            for(var c:ordered){
                var observed=level.getBlockState(c.pos());
                must(RealtyBuild.placementMatches(c.state(),observed)&&observed.getFluidState().isSourceOfType(net.minecraft.world.level.material.Fluids.WATER),
                        "Finished pool has full source and exact plants at "+c.pos()+": "+observed);
            }
            var finished=(RealtyBuild.Order)method(type,"order",String.class).invoke(poolJob,"completed");
            must(finished.spent()==poolCost&&finished.placed()==50&&finished.refund()==0,"Every actual pool placement billed exactly once");
            var bubble=Blocks.BUBBLE_COLUMN.defaultBlockState();
            var bubbleStep=new RealtyBuild.Step(pos,air,source,RealtySpeed.NORMAL.cents(),0);
            var bubbleJob=constructor.newInstance(UUID.randomUUID(),player.getUUID(),Level.OVERWORLD,false,bubbleStep.cost(),List.of(bubbleStep),"Bubble source",System.currentTimeMillis(),RealtySpeed.NORMAL.cents(),false,true,new RealtyPlacementRange(origin,200),0L,true,RealtySpeed.NORMAL);
            var satisfyFluid=method(type,"trySatisfyFluid",BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
            must((boolean)satisfyFluid.invoke(bubbleJob,bubble,false,none),"Natural bubble column satisfies a free source step without mutation");
            var bubbleDone=(RealtyBuild.Order)method(type,"order",String.class).invoke(bubbleJob,"completed");
            must(bubbleDone.spent()==0&&bubbleDone.placed()==0&&bubbleDone.refund()==bubbleStep.cost(),"Bubble source skip preserves exact refund/accounting");
            System.out.println("PASS: actual finished 5x5x2 aquatic pool (45 water + 5 plants; "+regenerated+" native regenerated sources), bottom-up paired vegetation (tall pair synthetic terms) and exact "+poolCost+" frozen cents, no source demolition or bubble double charge");
            must(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(pos).inflate(2)).isEmpty(),"Native displacement no item drops");
            System.out.println("PASS: "+checks+" level/mode combinations in both native eager and large scans; source preservation/demolition 0/10 cents, flow clear skip, changed-source quote rejection, no forged moving-liquid plans, actual paid displacements "+cost+" cents each, no drops/refund errors");
        }finally{offers.remove(player);players.remove(player.getUUID(),player);level.setBlock(pos,air,flags);level.setBlock(clearance,air,flags);}
    }
}

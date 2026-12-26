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
@net.minecraftforge.gametest.GameTestHolder("crypto_economy")
@net.minecraftforge.gametest.PrefixGameTestTemplate(false)
public final class RealtyTransientWaterNativeGameTest {
    @net.minecraft.gametest.framework.GameTest(template="empty",batch="realty_native_rail_geometry",timeoutTicks=100)
    public static void railGeometryWithAdjacentTrack(net.minecraft.gametest.framework.GameTestHelper h){
        var level=h.getLevel();var p=h.absolutePos(new BlockPos(4,3,4));
        int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
        var stone=Blocks.STONE.defaultBlockState();
        level.setBlock(p.below(),Blocks.REDSTONE_BLOCK.defaultBlockState(),flags);
        level.setBlock(p.north().below(),stone,flags);
        level.setBlock(p.north(),Blocks.POWERED_RAIL.defaultBlockState(),flags);
        var shape=net.minecraft.world.level.block.PoweredRailBlock.SHAPE;
        var target=Blocks.POWERED_RAIL.defaultBlockState().setValue(shape,net.minecraft.world.level.block.state.properties.RailShape.EAST_WEST);
        if(!RealtyRailPlacement.place(level,p,target,flags))throw new AssertionError("Native rail placement refused");
        if(!RealtyBuild.placementMatches(target,level.getBlockState(p)))throw new AssertionError("Blueprint shape rotated by neighbor: "+level.getBlockState(p));
        RealtyRailPlacement.refreshPower(level,p,level.getBlockState(p));
        h.runAfterDelay(3,()->{
            var found=level.getBlockState(p);
            if(!found.is(Blocks.POWERED_RAIL)||found.getValue(shape)!=target.getValue(shape)||!found.getValue(BlockStateProperties.POWERED))
                throw new AssertionError("Native geometry or signal did not survive ticks: "+found);
            level.setBlockAndUpdate(p.below(),stone);
            h.runAfterDelay(3,()->{
                var remaining=level.getBlockState(p);
                if(!remaining.is(Blocks.POWERED_RAIL)||remaining.getValue(shape)!=target.getValue(shape)||remaining.getValue(BlockStateProperties.POWERED))
                    throw new AssertionError("Signal removal altered paid geometry: "+remaining);
                h.succeed();
            });
        });
    }

    @net.minecraft.gametest.framework.GameTest(template="empty",batch="water-policy",timeoutTicks=300)
    public static void verify(net.minecraft.gametest.framework.GameTestHelper helper)throws Exception {
        nativeRun(helper.getLevel().getServer());
        helper.succeed();
    }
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
        var player=net.minecraftforge.common.util.FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"WaterPolicyFixture"));player.setPos(origin.getX()+.5,origin.getY(),origin.getZ()+.5);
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
            // Every flowing level (including falling water) has the same exact zero-fee consent as air.
            level.setBlock(pos,air,flags);var airQuote=both(server,player,offer,origin,target,false,false,List.of())[0].quote();
            int checks=0;
            for(var liquid:List.of(source,lava))for(int n=1;n<=15;n++){
                var flow=liquid.setValue(LiquidBlock.LEVEL,n);level.setBlock(pos,flow,flags);
                for(int mode=0;mode<3;mode++){
                    boolean replace=mode==1,full=mode==2;
                    var result=both(server,player,offer,origin,target,replace,full,List.of())[0];var q=result.quote();
                    must(!result.blocked()&&q.materials()==airQuote.materials()&&q.labor()==airQuote.labor()&&q.replacement()==0&&q.blocks()==1,"Flow is a paid target and not a demolition fee: "+n+"/"+mode);
                    if(replace||full)must(q.confirmedSite().size()==1&&q.confirmedSite().get(0).before().isAir(),"Confirmed frozen flow normalized to AIR");checks++;
                }
            }
            level.setBlock(pos,source,flags);
            must(both(server,player,offer,origin,target,false,false,List.of())[0].blocked(),"Default source water remains an obstruction for dry target");
            var replace=both(server,player,offer,origin,target,true,false,List.of())[0];var full=both(server,player,offer,origin,target,false,true,List.of())[0];
            must(!replace.blocked()&&replace.quote().replacement()==0&&replace.quote().confirmedSite().get(0).before()==source,"Explicit ordinary replacement confirms exact source with existing no-fee rule");
            must(!full.blocked()&&full.quote().replacement()==RealtyQuote.REPLACEMENT_CENTS&&full.quote().confirmedSite().get(0).before()==source,"Full demolition confirms exact source and charges 10 cents");
            var wetQuote=both(server,player,offer,origin,wetTarget,false,true,List.of())[0];must(!wetQuote.blocked()&&wetQuote.quote().replacement()==0&&wetQuote.quote().confirmedSite().get(0).before().isAir(),"Waterlogged target embeds and retains the source without destruction fee");
            must(!both(server,player,offer,origin,wetTarget,false,false,List.of())[0].blocked(),"Default source retaining target allowed");
            level.setBlock(pos,source.setValue(LiquidBlock.LEVEL,3),flags);var quotedFlow=both(server,player,offer,origin,target,false,true,List.of())[0].quote();
            level.setBlock(pos,air,flags);var quotedAir=both(server,player,offer,origin,target,false,true,List.of())[0].quote();must(quotedFlow.equals(quotedAir),"Flow vanishing before confirmation does not alter terms");
            level.setBlock(pos,source,flags);var newlySource=both(server,player,offer,origin,target,false,true,List.of())[0].quote();must(!RealtyBuild.sameConfirmedSite(quotedFlow.confirmedSite(),newlySource.confirmedSite())&&!quotedFlow.equals(newlySource),"Source appearing after AIR/flow consent requires a new quote/permission");
            level.setBlock(pos,air,flags);level.setBlock(clearance,source.setValue(LiquidBlock.LEVEL,5),flags);
            var flowClear=both(server,player,offer,origin,target,false,true,List.of(clearance))[0].quote();must(flowClear.blocks()==1&&flowClear.cleared()==0&&flowClear.replacement()==0&&flowClear.confirmedSite().size()==1,"Explicit AIR does not clear ephemeral water or invent a paid action");
            level.setBlock(clearance,source,flags);var sourceClear=both(server,player,offer,origin,target,false,true,List.of(clearance))[0].quote();must(sourceClear.blocks()==2&&sourceClear.cleared()==1&&sourceClear.replacement()==10,"Full demolition explicitly clears source with 10-cent fee");
            for(var obstacle:List.of(lava,stone,chest,wet)){
                level.setBlock(pos,obstacle,flags);must(both(server,player,offer,origin,List.of(new LitematicReader.Cell(pos,Blocks.DIRT.defaultBlockState())),false,false,List.of())[0].blocked(),"No free exception for a lava source, actual solid, embedded water or container: "+obstacle);
            }
            level.setBlock(pos,lava,flags);
            var paidLava=both(server,player,offer,origin,target,false,true,List.of())[0];
            must(!paidLava.blocked()&&paidLava.quote().replacement()==RealtyQuote.REPLACEMENT_CENTS,"Explicit lava source removal still pays the same demolition fee");
            must(RealtyBuild.quotedPlacementBefore(source.setValue(LiquidBlock.LEVEL,2),stone,true)!=air,"Unexpected block entity in transient water protects it");
            must(RealtyBuild.quotedPlacementBefore(source,chest,false)==source,"No source exception to build waterlogged container");
            // Verify the exact runtime job gate, budget and actual native paid placement, not an already-satisfied skip.
            Class<?> type=Class.forName(RealtyBuild.class.getName()+"$Job");
            var constructor=type.getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class,RealtySpeed.class);constructor.setAccessible(true);
            long cost=airQuote.materials()+airQuote.labor();var step=new RealtyBuild.Step(pos,air,stone,cost,0);
            var job=constructor.newInstance(UUID.randomUUID(),player.getUUID(),Level.OVERWORLD,false,cost,List.of(step),"Water policy",System.currentTimeMillis(),RealtySpeed.NORMAL.cents(),false,true,new RealtyPlacementRange(origin,200),0L,true,RealtySpeed.NORMAL);
            var runtime=method(type,"mayPlaceIntoFlow",RealtyBuild.Step.class,BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
            var embed=method(type,"mayEmbedWaterSource",RealtyBuild.Step.class,BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
            var none=RealtyInventoryMaterials.PlacementReceipt.NONE;var flow=source.setValue(LiquidBlock.LEVEL,7);
            must((boolean)runtime.invoke(job,step,flow,false,none),"Frozen AIR accepts actual moving water at execution");
            must(!(boolean)runtime.invoke(job,step,source,false,none)&&!(boolean)embed.invoke(job,step,source,false,none)&&!RealtyBuild.frozenBeforeMatches(air,source,true),"Source after flow/air quote pauses a dry order even if earlier mode was replacement");
            must(!(boolean)runtime.invoke(job,step,chest,true,none),"Actual device cannot enter flow branch");
            for(var receipt:RealtyInventoryMaterials.PlacementReceipt.values())if(receipt!=none)must(!(boolean)runtime.invoke(job,step,flow,false,receipt),"No paid/ambiguous receipt repeat");
            level.setBlock(pos,flow,flags);must(!RealtyBuild.paidPlacementVisible(stone,flow,false),"Flow is not proof of paid target");
            must(level.setBlock(pos,stone,flags)&&level.getBlockState(pos)==stone,"Actual native displacement and exact target placement");method(type,"advance").invoke(job);
            var order=(RealtyBuild.Order)method(type,"order",String.class).invoke(job,"completed");must(order.spent()==cost&&order.placed()==1&&order.refund()==0,"One actual paid target, exact budget, no duplicate grant/refund");
            must(level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(pos).inflate(2)).isEmpty(),"Native displacement no item drops");
            System.out.println("PASS: "+checks+" level/mode combinations in both native eager and large scans; source preservation/demolition 0/10 cents, explicit-air flow skip, changed-source quote rejection, actual paid displacement "+cost+" cents, no drops/refund");
        }finally{offers.remove(player);players.remove(player.getUUID(),player);level.setBlock(pos,air,flags);level.setBlock(clearance,air,flags);}
    }
}

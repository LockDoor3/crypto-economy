package com.sss.cryptoeconomy.realty;

import com.sss.cryptoexchange.economy.GameWallet;
import com.sss.cryptoexchange.economy.RealtyAccess;
import java.math.BigInteger;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Eager/sliced preflight and an actual paid order use the same narrow vanilla water policy. */
@GameTestHolder("crypto_economy")
@PrefixGameTestTemplate(false)
public class RealtyWaterPlacementGameTest {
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


    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE|Block.UPDATE_SUPPRESS_DROPS;
    private static ServerPlayer owner(GameTestHelper h,String name)throws Exception{
        var player=RealtyServerGameTest.peer(h,name);
        var home=h.absolutePos(new BlockPos(1,1,1));
        player.setPos(home.getX()+.5,home.getY(),home.getZ()+.5);
        h.assertTrue(GameWallet.change(player.server,player.getUUID(),UUID.randomUUID(),BigInteger.ZERO,BigInteger.valueOf(5000000L)),"Funding");
        var access=RealtyAccess.status(player);
        h.assertTrue(access.unlocked()||RealtyAccess.confirm(player,access.priceCents()).status().unlocked(),"Access");
        var forge=player.getPersistentData();var data=forge.getCompound(Player.PERSISTED_NBT_TAG);
        var learned=data.getCompound("crypto_economy_studied_items");
        learned.putBoolean("minecraft:stone",true);learned.putBoolean("minecraft:quartz_slab",true);
        data.put("crypto_economy_studied_items",learned);forge.put(Player.PERSISTED_NBT_TAG,data);
        return player;
    }
    private static RealtyBuild.Offer offer(ServerPlayer p,LitematicReader.Blueprint bp){
        return RealtyBuild.bindOriginal(p,RealtyBuild.beginOffer(p,p.position()),bp);
    }
    private static RealtyBuild.Preflight quoteBoth(GameTestHelper h,ServerPlayer p,RealtyBuild.Offer offer,
            BlockPos origin,List<LitematicReader.Cell> targets,boolean replace,boolean full,List<BlockPos> clear){
        var eager=RealtyBuild.preflight(p,offer,origin,targets,RealtySpeed.NORMAL,replace,full,clear);
        var future=RealtyLargePreflight.quote(p,offer,origin,targets,RealtySpeed.NORMAL,replace,full,clear,()->true);
        for(int i=0;i<200&&!future.isDone();i++)RealtyLargePreflight.tick(p.server);
        h.assertTrue(future.isDone(),"Sliced survey finished");
        var packed=future.join();
        h.assertTrue(eager.blocked()==packed.blocked()&&(!eager.blocked()
                ||Objects.equals(eager.blocker()==null?null:eager.blocker().reason(),packed.blocker()==null?null:packed.blocker().reason())),
                "Eager/sliced reason parity");
        if(!eager.blocked())h.assertTrue(eager.quote().equals(packed.quote()),"Eager/sliced quote parity");
        return eager;
    }

    @GameTest(template="empty",batch="realty_native_water_quote",timeoutTicks=300)
    public static void flowingWaterQuote(GameTestHelper h)throws Exception{
        var p=owner(h,"WaterQuoteOwner");var level=h.getLevel();var origin=h.absolutePos(new BlockPos(5,2,4));
        var air=Blocks.AIR.defaultBlockState();var source=Blocks.WATER.defaultBlockState();
        var stone=Blocks.STONE.defaultBlockState();var cleared=origin.east(2);
        var bp=new LitematicReader.Blueprint("Water quote",List.of(new LitematicReader.Cell(BlockPos.ZERO,stone)),List.of(new BlockPos(2,0,0)));
        var offer=offer(p,bp);var targets=RealtyPose.transform(bp,origin,0,false);var clear=RealtyPose.transformAir(bp,origin,0,false);
        level.setBlock(origin,air,FLAGS);level.setBlock(cleared,air,FLAGS);
        var baseline=quoteBoth(h,p,offer,origin,targets,false,false,List.of()).quote();
        for(var liquid:List.of(source,Blocks.LAVA.defaultBlockState()))for(int i=1;i<=15;i++){
            var flow=liquid.setValue(LiquidBlock.LEVEL,i);
            level.setBlock(origin,flow,FLAGS);level.setBlock(cleared,flow,FLAGS);
            for(int mode=0;mode<3;mode++){
                boolean replace=mode>0,full=mode==2;
                var q=quoteBoth(h,p,offer,origin,targets,replace,full,full?clear:List.of());
                h.assertTrue(!q.blocked()&&q.quote().materials()==baseline.materials()&&q.quote().labor()==baseline.labor()
                        &&q.quote().replacement()==0&&q.quote().cleared()==0,"Moving fluid costs no demolition at level "+i+": "+liquid);
            }
        }
        level.setBlock(origin,source,FLAGS);
        h.assertTrue(quoteBoth(h,p,offer,origin,targets,false,false,List.of()).blocked(),"A dry target may not displace a source");
        var removal=quoteBoth(h,p,offer,origin,targets,true,true,List.of());
        h.assertTrue(!removal.blocked()&&removal.quote().replacement()==10,"Demolition consent and fee retained");
        var lava=Blocks.LAVA.defaultBlockState();level.setBlock(origin,lava,FLAGS);
        h.assertTrue(quoteBoth(h,p,offer,origin,targets,false,false,List.of()).blocked(),"Lava source is protected without confirmation");
        var lavaRemoval=quoteBoth(h,p,offer,origin,targets,true,true,List.of());
        h.assertTrue(!lavaRemoval.blocked()&&lavaRemoval.quote().replacement()==10,"Paid explicit lava source demolition");
        var wet=Blocks.QUARTZ_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
        level.setBlock(origin,source,FLAGS);
        h.assertTrue(RealtyBuild.quotedPlacementBefore(source,wet,false).isAir(),"Wet target retains source");
        h.assertTrue(RealtyBuild.quotedPlacementBefore(source,wet,true)==source,"Device guard");
        h.assertTrue(RealtyBuild.quotedPlacementBefore(source,Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true),false)==source,"Storage is not an allowed water embed");
        h.succeed();
    }

    private static boolean source(BlockState state){
        return state.getFluidState().isSource()&&state.getFluidState().getType()==Fluids.WATER;
    }
    @GameTest(template="empty",batch="realty_native_water_retention",timeoutTicks=300)
    public static void retainedSourcePlacement(GameTestHelper h)throws Exception{
        var p=owner(h,"WaterBuildOwner");var level=h.getLevel();var origin=h.absolutePos(new BlockPos(5,2,4));
        var later=origin.east(2);var air=Blocks.AIR.defaultBlockState();
        var water=Blocks.WATER.defaultBlockState();var wet=Blocks.QUARTZ_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true);
        level.setBlock(origin.below(),Blocks.STONE.defaultBlockState(),FLAGS);
        level.setBlock(later.below(),Blocks.STONE.defaultBlockState(),FLAGS);
        level.setBlock(origin,water,FLAGS);level.setBlock(later,air,FLAGS);
        var bp=new LitematicReader.Blueprint("Retained water",List.of(new LitematicReader.Cell(BlockPos.ZERO,wet),
                new LitematicReader.Cell(new BlockPos(2,0,0),wet)));
        var offer=offer(p,bp);var targets=RealtyPose.transform(bp,origin,0,false);
        var q=quoteBoth(h,p,offer,origin,targets,false,false,List.of());
        h.assertTrue(!q.blocked()&&q.quote().blocks()==2&&q.quote().replacement()==0,"Waterlogged targets are valid without demolition");
        var id=UUID.randomUUID();var result=RealtyBuild.start(p,offer,origin,id,targets,RealtySpeed.NORMAL,false,false,List.of(),q.quote(),"Retained water");
        h.assertTrue(result.accepted(),"Start actual server order "+result.code());
        // A newly formed ordinary source after the frozen AIR quote is also retained, not treated
        // as a free removal or as evidence that the actual paid block was ever placed.
        level.setBlock(later,water,FLAGS);
        h.succeedWhen(()->{
            var finished=RealtyBuild.orders(p).stream().filter(o->o.id().equals(id)&&o.status().equals("completed")).findFirst().orElse(null);
            h.assertTrue(finished!=null,"Order must complete");
            h.assertTrue(RealtyBuild.placementMatches(wet,level.getBlockState(origin))&&source(level.getBlockState(origin)),"Initial source retained");
            h.assertTrue(RealtyBuild.placementMatches(wet,level.getBlockState(later))&&source(level.getBlockState(later)),"New source retained");
            h.assertTrue(finished.placed()==2&&finished.blocks()==2&&finished.refund()==0,"Each actual block billed once");
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new AABB(origin).inflate(5)).isEmpty(),"No dropped or duplicated blocks");
        });
    }
}

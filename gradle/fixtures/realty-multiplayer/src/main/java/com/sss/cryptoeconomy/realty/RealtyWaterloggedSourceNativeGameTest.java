package com.sss.cryptoeconomy.realty;

import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;

/** Real Hitech geometry and real scheduled vanilla water ticks at NORMAL (10 blocks/s). */
@net.minecraftforge.gametest.GameTestHolder("crypto_economy")
@net.minecraftforge.gametest.PrefixGameTestTemplate(false)
public final class RealtyWaterloggedSourceNativeGameTest {
    @net.minecraft.gametest.framework.GameTest(template="empty",batch="water-hitech",timeoutTicks=500)
    public static void verify(net.minecraft.gametest.framework.GameTestHelper helper)throws Exception {
        Path file=Files.createTempFile("eco-hitech-wet-", ".schem");
        try(var stream=RealtyWaterloggedSourceNativeGameTest.class.getResourceAsStream("/crypto_economy/starter_schematics/Hitech house.schem")){
            if(stream==null)throw new AssertionError("Bundled Hitech schematic unavailable");
            Files.copy(stream,file,StandardCopyOption.REPLACE_EXISTING);
            start(helper.getLevel().getServer(),file);
        }finally{Files.deleteIfExists(file);}
        helper.onEachTick(()->{
            try{if(tick(helper.getLevel().getServer()))helper.succeed();}
            catch(Exception failure){throw new RuntimeException(failure);}
        });
    }
    private static final RealtyInventoryMaterials.PlacementReceipt NONE=RealtyInventoryMaterials.PlacementReceipt.NONE;
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
    private static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static Method method(Class<?> type,String name,Class<?>... params)throws Exception{var m=type.getDeclaredMethod(name,params);m.setAccessible(true);return m;}
    private static Field field(Class<?> type,String name)throws Exception{var f=type.getDeclaredField(name);f.setAccessible(true);return f;}
    private static final class Run{
        final ServerLevel level;final List<RealtyBuild.Step> steps;final Object job;final Method embed,flow,advance,order;final RealtyBuildPace pace=new RealtyBuildPace(RealtySpeed.NORMAL);
        final long total;final int start;int cursor,regenerated,flowing,pauseUntil;boolean paused,direct;
        Run(ServerLevel level,List<RealtyBuild.Step> steps,Object job,Method embed,Method flow,Method advance,Method order,long total,int start){this.level=level;this.steps=steps;this.job=job;this.embed=embed;this.flow=flow;this.advance=advance;this.order=order;this.total=total;this.start=start;}
    }
    private static Run run;
    public static void start(MinecraftServer server,Path file)throws Exception{
        var level=server.overworld();var origin=new BlockPos(-32,150,0);var bp=SchemeImports.readAnchored(file,RealtyLimits.DEFAULT,true);
        var cells=RealtyPose.transform(bp,origin,0,false);
        for(var c:cells){var p=c.pos();level.setChunkForced(p.getX()>>4,p.getZ()>>4,true);level.getChunkAt(p);}
        var wet=cells.stream().filter(c->c.state().getFluidState().isSourceOfType(Fluids.WATER)).sorted(Comparator.comparingInt((LitematicReader.Cell c)->RealtyBuild.placementStage(c.state())).thenComparingInt(c->c.pos().getY()).thenComparingLong(c->c.pos().asLong())).toList();
        must(wet.size()==36&&wet.stream().allMatch(c->c.state().is(Blocks.QUARTZ_SLAB)||c.state().is(Blocks.QUARTZ_STAIRS)),"Native Hitech contains 36 contiguous waterlogged slabs/stairs and no loose water source");
        // Pre-place the non-water footprint as test terrain; waterlogged portion alone follows actual normal pace.
        for(var c:cells)if(c.state().getFluidState().isEmpty())level.setBlock(c.pos(),c.state(),FLAGS);
        for(var c:wet)must(level.getBlockState(c.pos()).isAir(),"Quoted air in the waterlogged footprint");
        var priced=RealtyQuote.calculateDetailed(wet,RealtySpeed.NORMAL.cents(),(item,count)->com.sss.cryptoeconomy.ShopMaterialPrice.realtyCents(server,item,count));
        must(priced.quote().unavailable().isEmpty(),"Actual waterlogged materials priced");
        var steps=new ArrayList<RealtyBuild.Step>();long total=0;
        for(var c:wet){long cost=priced.cellCents().get(c.pos());steps.add(new RealtyBuild.Step(c.pos(),Blocks.AIR.defaultBlockState(),c.state(),cost,0));total=Math.addExact(total,cost);}
        Class<?> type=Class.forName(RealtyBuild.class.getName()+"$Job");
        var constructor=type.getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class,RealtySpeed.class);constructor.setAccessible(true);
        var job=constructor.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,false,total,steps,"Hitech wet footprint",System.currentTimeMillis(),RealtySpeed.NORMAL.cents(),false,true,new RealtyPlacementRange(origin,200),0L,true,RealtySpeed.NORMAL);
        var embed=method(type,"mayEmbedWaterSource",RealtyBuild.Step.class,BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
        var flow=method(type,"mayPlaceIntoFlow",RealtyBuild.Step.class,BlockState.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
        var sample=steps.stream().filter(s->s.after().is(Blocks.QUARTZ_SLAB)).findFirst().orElseThrow();var source=Blocks.WATER.defaultBlockState();var lava=Blocks.LAVA.defaultBlockState();var air=Blocks.AIR.defaultBlockState();
        must((boolean)embed.invoke(job,sample,source,false,NONE),"Existing exact water source can be retained inside the frozen paid slab");
        must(!(boolean)embed.invoke(job,new RealtyBuild.Step(sample.pos(),air,sample.after().setValue(BlockStateProperties.WATERLOGGED,false),sample.cost(),0),source,false,NONE),"Dry target cannot destroy a source");
        must(!(boolean)embed.invoke(job,sample,lava,false,NONE)&&!(boolean)embed.invoke(job,sample,Blocks.STONE.defaultBlockState(),false,NONE)&&!(boolean)embed.invoke(job,sample,source,true,NONE),"Lava, solid, device remain protected");
        must(!(boolean)embed.invoke(job,new RealtyBuild.Step(sample.pos(),Blocks.STONE.defaultBlockState(),sample.after(),sample.cost(),0),source,false,NONE),"Changed confirmed non-air origin rejected");
        must(!(boolean)embed.invoke(job,new RealtyBuild.Step(sample.pos(),air,Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,true),sample.cost(),0),source,false,NONE),"Waterlogged container excluded");
        for(var receipt:RealtyInventoryMaterials.PlacementReceipt.values())if(receipt!=NONE)must(!(boolean)embed.invoke(job,sample,source,false,receipt),"Paid/ambiguous receipt cannot trigger another placement");
        run=new Run(level,List.copyOf(steps),job,embed,flow,method(type,"advance"),method(type,"order",String.class),total,server.getTickCount());
    }
    public static boolean tick(MinecraftServer server)throws Exception{
        var r=run;if(r==null)return false;
        if(server.getTickCount()-r.start>350)throw new AssertionError("Native tick fixture exceeded pace budget");
        // The live order had a missing-material pause immediately before the obstruction. Let real
        // scheduled fluid ticks run between the first adjacent wet cells and the next paid placement.
        if(r.cursor==19&&!r.paused){r.paused=true;r.pauseUntil=server.getTickCount()+60;r.pace.resetForResume();return false;}
        if(r.paused&&server.getTickCount()<r.pauseUntil)return false;
        int allowance=r.pace.dispatch(server.getTickCount());
        while(allowance-->0&&r.cursor<r.steps.size()){
            var step=r.steps.get(r.cursor);var current=r.level.getBlockState(step.pos());
            // A dedicated fixture with no online players can have no block-ticking range even
            // when the chunks are forced. Exercise the exact vanilla scheduled callback directly
            // against the same Hitech world geometry if the 60 actual ticks left this cell dry.
            if(r.cursor==19&&!current.getFluidState().isSourceOfType(Fluids.WATER)){
                boolean ticking=r.level.shouldTickBlocksAt(new net.minecraft.world.level.ChunkPos(step.pos()).toLong());
                for(int n=0;n<6;n++){
                    for(var direction:net.minecraft.core.Direction.Plane.HORIZONTAL){var pos=step.pos().relative(direction);var state=r.level.getBlockState(pos);if(state.getFluidState().isSourceOfType(Fluids.WATER))state.getFluidState().tick(r.level,pos);}
                    var state=r.level.getBlockState(step.pos());if(!state.getFluidState().isEmpty())state.getFluidState().tick(r.level,step.pos());
                }
                current=r.level.getBlockState(step.pos());r.direct=current.getFluidState().isSourceOfType(Fluids.WATER);
                System.out.println("Native direct scheduled-callback probe, block-ticking range="+ticking+", target="+current);
            }
            boolean oldAccepted=RealtyBuild.frozenBeforeMatches(step.before(),current,true)||(boolean)r.flow.invoke(r.job,step,current,false,NONE);
            boolean newAccepted=(boolean)r.embed.invoke(r.job,step,current,false,NONE);
            if(RealtyBuild.looseFlow(current))r.flowing++;
            if(r.cursor==19)System.out.println("After 60-tick material wait: target="+current+", below="+r.level.getBlockState(step.pos().below())+", neighbors="+java.util.stream.Stream.of(net.minecraft.core.Direction.NORTH,net.minecraft.core.Direction.SOUTH,net.minecraft.core.Direction.WEST,net.minecraft.core.Direction.EAST).map(d->r.level.getBlockState(step.pos().relative(d)).toString()).toList());
            if(current.is(Blocks.WATER)&&current.getFluidState().isSourceOfType(Fluids.WATER)){
                must(!oldAccepted&&newAccepted,"Old gate paused on naturally regenerated level=0 source; new gate accepts only preserved source");
                must(!RealtyBuild.paidPlacementVisible(step.after(),current,false),"Regenerated water is not evidence of a paid placement");
                r.regenerated++;
            }
            must(oldAccepted||newAccepted,"Unexpected native obstruction at "+step.pos()+": "+current);
            must(r.level.setBlock(step.pos(),step.after(),FLAGS),"Actual native waterlogged placement");
            var observed=r.level.getBlockState(step.pos());must(RealtyBuild.placementMatches(step.after(),observed)&&observed.getFluidState().isSourceOfType(Fluids.WATER),"Exact target and source retained");
            r.advance.invoke(r.job);r.cursor++;
            r.level.scheduleTick(step.pos(),observed.getFluidState().getType(),5);
        }
        if(r.cursor!=r.steps.size())return false;
        must(r.regenerated>0,"Native water callback must reproduce at least one regenerated source (flowing cells="+r.flowing+")");
        var terminal=(RealtyBuild.Order)r.order.invoke(r.job,"completed");
        must(terminal.placed()==r.steps.size()&&terminal.spent()==r.total&&terminal.refund()==0,"Every actual waterlogged block billed once, no fabricated skip/refund");
        System.out.println("PASS: actual Hitech 36 waterlogged cells, "+r.regenerated+" regenerated sources reproduced at normal 10 blocks/s with material wait (direct native callback used="+r.direct+"), source retained, "+r.total+" exact frozen cents, 0 refund; dry/lava/solid/container/receipt protections intact");run=null;return true;
    }
}

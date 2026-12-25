package com.sss.cryptoeconomy.realty;

import java.lang.reflect.*;
import java.util.*;
import java.nio.file.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;

public final class RealtyRailRecoveryTest {
    private static void must(boolean v,String s){if(!v)throw new AssertionError(s);}
    private static Field f(Class<?> c,String s)throws Exception{var v=c.getDeclaredField(s);v.setAccessible(true);return v;}
    private static Method m(Class<?> c,String s,Class<?>... t)throws Exception{var v=c.getDeclaredMethod(s,t);v.setAccessible(true);return v;}
    private static BlockState rail(Block b,RailShape shape){return b.defaultBlockState().setValue(((BaseRailBlock)b).getShapeProperty(),shape);}
    private static LevelReader world(Map<BlockPos,BlockState> blocks){return (LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},(p,m,a)->{
        if(m.getName().equals("getBlockState"))return blocks.getOrDefault(a[0],Blocks.AIR.defaultBlockState());
        throw new AssertionError("Unexpected world access: "+m.getName());});}
    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();SharedConstants.tryDetectVersion();var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        var air=Blocks.AIR.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();var pos=new BlockPos(3,64,3);int n=0;
        int flags=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;
        for(var block:List.of(Blocks.RAIL,Blocks.POWERED_RAIL,Blocks.ACTIVATOR_RAIL,Blocks.DETECTOR_RAIL))for(var state:block.getStateDefinition().getPossibleStates()){
            n++;must(RealtyRailPlacement.vanilla(state),"native whitelist");
            must(RealtyRailPlacement.flags(state,flags)==(flags|Block.UPDATE_SKIP_ON_PLACE),"skip only onPlace");
            must(RealtyBuild.placementMatches(state,RealtyRailPlacement.initialState(state)),"dynamic power only normalization");
            must(!RealtyBuild.placementMatches(state,state.setValue(BlockStateProperties.WATERLOGGED,!state.getValue(BlockStateProperties.WATERLOGGED))),"waterlogging exact");
            for(var shape:((BaseRailBlock)block).getShapeProperty().getPossibleValues())if(shape!=state.getValue(((BaseRailBlock)block).getShapeProperty()))
                must(!RealtyBuild.placementMatches(state,rail(block,shape).setValue(BlockStateProperties.WATERLOGGED,state.getValue(BlockStateProperties.WATERLOGGED))),"shape exact");
            must(RealtyBuild.placementStage(stone)<RealtyBuild.placementStage(state)&&RealtyBuild.placementStage(state)<RealtyBuild.placementStage(Blocks.WATER.defaultBlockState()),"solid floors before rails, liquids last");
            must(RealtyAttachmentSupport.missing(state,world(Map.of()),pos).equals(pos.below()),"reject missing lower support");
            var slope=RealtyRailPlacement.slope(state);var map=new HashMap<BlockPos,BlockState>();map.put(pos.below(),stone);
            if(slope!=null){must(RealtyAttachmentSupport.missing(state,world(map),pos).equals(pos.relative(slope)),"required ascending side checked");map.put(pos.relative(slope),stone);}
            must(RealtyAttachmentSupport.missing(state,world(map),pos)==null,"correct support configuration");
        }
        for(var block:List.of(Blocks.CHEST,Blocks.REDSTONE_WIRE,Blocks.STONE,Blocks.LEVER))must(RealtyRailPlacement.flags(block.defaultBlockState(),flags)==flags,"no generic skip onPlace");
        Path tmp=Files.createTempDirectory("realty-rail-holds-");try{
            for(int size:new int[]{7,RealtyPackedPlan.THRESHOLD})manifest(tmp.resolve("job-"+size),size);
        }finally{try(var files=Files.walk(tmp)){for(var file:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(file);}}
        System.out.println("PASS "+n+" native rail configurations: exact rail shapes, waterlogged, floor/slope survival, flags, v5/v6 to v19 durable hold/reload (ordinary + packed), invalid hold rejection.");
    }
    private static void manifest(Path file,int size)throws Exception{
        var air=Blocks.AIR.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();
        var rail=rail(Blocks.POWERED_RAIL,RailShape.EAST_WEST);var steps=new ArrayList<RealtyBuild.Step>();
        for(int i=0;i<size;i++)steps.add(new RealtyBuild.Step(new BlockPos(i%73,64,i/73),air,i==1?rail:stone,101,0));
        Class<?> job=Class.forName(RealtyBuild.class.getName()+"$Job"),store=Class.forName(RealtyBuild.class.getName()+"$Store");
        var ctor=job.getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class);ctor.setAccessible(true);
        var obj=ctor.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,false,101L*size,steps,"Rail recovery",1L,100L,true,true,new RealtyPlacementRange(new BlockPos(32,64,32),200),0L,true);
        var open=store.getDeclaredConstructor(Path.class);open.setAccessible(true);var write=m(store,"write",job);var ref=f(store,"job");var writer=open.newInstance(file);
        m(job,"advance",boolean.class).invoke(obj,false);
        write.invoke(writer,obj);must(ref.get(open.newInstance(file))!=null,"pre-rail legacy manifest");
        var receipt=m(RealtyBuild.class,"recoveryBlocked",job,ServerPlayer.class);
        must(!(boolean)receipt.invoke(null,obj,null),"normal cash order not held");
        f(job,"railHoldStep").setInt(obj,1);must((boolean)receipt.invoke(null,obj,null),"in-memory prevents cancellation/refund while unresolved");
        write.invoke(writer,obj);var good=NbtIo.readCompressed(file,NbtAccounter.create(1L<<26));
        must(good.getIntOr("version",0)==19&&good.getIntOr("railHoldStep",-1)==1,"durable hold marker");
        var loaded=ref.get(open.newInstance(file));must(loaded!=null&&(boolean)receipt.invoke(null,loaded,null),"holds remain after save and restart");
        var order=m(job,"order",String.class);must(order.invoke(obj,"waiting_recovery").equals(order.invoke(loaded,"waiting_recovery")),"prefix unchanged; no paid proof for uncertain cell");
        var wrong=good.copy();wrong.putInt("railHoldStep",0);NbtIo.writeCompressed(wrong,file);must(ref.get(open.newInstance(file))==null,"reject wrong hold cursor");
        wrong=good.copy();wrong.putInt("railHoldStep",2);wrong.putInt("cursor",2);NbtIo.writeCompressed(wrong,file);must(ref.get(open.newInstance(file))==null,"reject hold on arbitrary solid");
        wrong=good.copy();wrong.putInt("version",wrong.getIntOr("railHoldBase",0));NbtIo.writeCompressed(wrong,file);must(ref.get(open.newInstance(file))==null,"reject unversioned hold");
        wrong=good.copy();wrong.putInt("railHoldBase",19);NbtIo.writeCompressed(wrong,file);must(ref.get(open.newInstance(file))==null,"reject unknown hold base");
    }
}

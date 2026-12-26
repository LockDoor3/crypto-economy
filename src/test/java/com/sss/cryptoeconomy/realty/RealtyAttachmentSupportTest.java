package com.sss.cryptoeconomy.realty;

import java.lang.reflect.*;
import java.util.*;
import java.nio.file.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class RealtyAttachmentSupportTest {
    private static void must(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    private static Method method(Class<?> c,String s,Class<?>... t)throws Exception{var v=c.getDeclaredMethod(s,t);v.setAccessible(true);return v;}
    private static Field field(Class<?> c,String s)throws Exception{var v=c.getDeclaredField(s);v.setAccessible(true);return v;}
    private static final RealtyInventoryMaterials.PlacementReceipt NONE=RealtyInventoryMaterials.PlacementReceipt.NONE;

    // Real BlockState.canSurvive and vanilla blocks; the read-only world contains exactly one support.
    private static boolean survives(BlockState target,BlockPos pos,BlockPos support,BlockState under){
        LevelReader level=(LevelReader)Proxy.newProxyInstance(LevelReader.class.getClassLoader(),new Class<?>[]{LevelReader.class},
                (proxy,m,args)->{
                    if(m.getName().equals("getBlockState"))return support.equals(args[0])?under:Blocks.AIR.defaultBlockState();
                    throw new AssertionError("Unexpected world access: "+m.getName());
                });
        return target.canSurvive(level,pos);
    }

    public static void main(String[] args)throws Exception{
        SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        var air=Blocks.AIR.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();var p=new BlockPos(4,64,5);
        // Forge standalone Bootstrap skips native state caches (legacy isSolid for WallSignBlock).
        air.initCache();stone.initCache();Blocks.HOPPER.defaultBlockState().initCache();
        var signs=BuiltInRegistries.BLOCK.stream().filter(b->b instanceof WallSignBlock).toList();
        must(!signs.isEmpty(),"vanilla wall signs available");
        var states=new ArrayList<BlockState>();
        for(var type:List.of(Blocks.REDSTONE_WIRE,Blocks.REPEATER,Blocks.COMPARATOR,Blocks.LEVER,signs.get(0)))
            states.addAll(type.getStateDefinition().getPossibleStates());
        for(var s:states){
            Direction d=RealtyAttachmentSupport.direction(s);must(d!=null,"identified attachment "+s);
            must(!survives(s,p,p.relative(d),air),"air cannot hold "+s);
            must(survives(s,p,p.relative(d),stone),"correct stone face supports "+s);
            must(!survives(s,p,p.relative(d.getOpposite()),stone),"wrong stone face does not support "+s);
            must(RealtyBuild.placementStage(stone)<RealtyBuild.placementStage(s),"supports first");
        }
        // Every supported wall family must actually require the indicated face, not the opposite.
        for(var block:List.of(Blocks.WALL_TORCH,Blocks.SOUL_WALL_TORCH,Blocks.REDSTONE_WALL_TORCH,
                Blocks.LADDER,Blocks.WHITE_WALL_BANNER,Blocks.STONE_BUTTON,Blocks.OAK_WALL_SIGN)){
            int tested=0;
            for(var state:block.getStateDefinition().getPossibleStates()){
                if(!RealtyAttachmentSupport.wallAttachment(state))continue;
                Direction d=RealtyAttachmentSupport.direction(state);tested++;
                must(d==state.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite(),"backing direction "+state);
                must(!survives(state,p,p.relative(d),air)&&survives(state,p,p.relative(d),stone)
                        &&!survives(state,p,p.relative(d.getOpposite()),stone),"one true backing face "+state);
            }
            must(tested>=4,"north/south/east/west coverage "+block);
        }
        // Vanilla wire accepts hopper tops even though their support differs from a full stone block.
        must(survives(Blocks.REDSTONE_WIRE.defaultBlockState(),p,p.below(),Blocks.HOPPER.defaultBlockState()),"native hopper exception");
        for(var b:List.of(Blocks.CHEST,Blocks.WHITE_BED,Blocks.BEDROCK,Blocks.IRON_DOOR,Blocks.DIAMOND_BLOCK,Blocks.WATER))
            must(RealtyAttachmentSupport.direction(b.defaultBlockState())==null,"not in whitelist: "+b);
        var base=Files.createTempDirectory("realty-attachments-");
        try{
            for(int n:new int[]{8,RealtyPackedPlan.THRESHOLD})checkCheckpoint(base.resolve("order-"+n),n);
        }finally{try(var files=Files.walk(base)){for(var f:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(f);}}
        System.out.println("PASS: "+states.size()+" native attachment states on air, stone and wrong side; protected targets, held receipts, planned supports, paid/skip prefixes, v5/v6 and v18 ordinary/packed checkpoints.");
    }

    private static void checkCheckpoint(Path file,int n)throws Exception{
        var air=Blocks.AIR.defaultBlockState();var wire=Blocks.REDSTONE_WIRE.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();
        var steps=new ArrayList<RealtyBuild.Step>();
        for(int i=0;i<n;i++){
            // 0 is dangling; 1 has a real planned support in the frozen suffix, 2.. are plain stones.
            var pos=i==2?steps.get(1).pos().below():new BlockPos(i%73,64,i/73);
            steps.add(new RealtyBuild.Step(pos,air,i<2?wire:stone,101,0));
        }
        var job=Class.forName(RealtyBuild.class.getName()+"$Job");
        var ctor=job.getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class);ctor.setAccessible(true);
        var obj=ctor.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,false,101L*n,steps,"Attachments",1L,100L,true,true,new RealtyPlacementRange(new BlockPos(32,64,32),200),0L,true);
        var store=Class.forName(RealtyBuild.class.getName()+"$Store");
        var open=store.getDeclaredConstructor(Path.class);open.setAccessible(true);
        var held=field(store,"job");var write=method(store,"write",job);
        var skip=method(job,"skipUnsupported",RealtyBuild.Step.class,BlockState.class,boolean.class,boolean.class,RealtyInventoryMaterials.PlacementReceipt.class);
        var advance=method(job,"advance",boolean.class);var order=method(job,"order",String.class);
        var writer=open.newInstance(file);write.invoke(writer,obj);
        var oldTag=NbtIo.readCompressed(file.toFile());
        must(oldTag.getInt("version")==(n>=RealtyPackedPlan.THRESHOLD?6:5),"untouched raw legacy format");
        var oldRestored=held.get(open.newInstance(file));must(oldRestored!=null,"raw legacy checkpoint loads unmodified");
        must(!(boolean)skip.invoke(oldRestored,steps.get(0),air,false,true,NONE),"restored cursor never infers an unbilled skip");

        var partialBefore=(RealtyBuild.Order)order.invoke(obj,"cancelled");
        for(var rc:RealtyInventoryMaterials.PlacementReceipt.values())if(rc!=NONE)
            must(!(boolean)skip.invoke(obj,steps.get(0),air,false,true,rc),"no skip on paid/uncertain receipt");
        must(!(boolean)skip.invoke(obj,steps.get(0),air,true,true,NONE),"no skip over block entity");
        must(!(boolean)skip.invoke(obj,steps.get(0),Blocks.CHEST.defaultBlockState(),false,true,NONE),"no skip over protected contents");
        must(!(boolean)skip.invoke(obj,steps.get(0),air,false,false,NONE),"not a free escape for arbitrary solid supports");
        must(!(boolean)skip.invoke(obj,steps.get(1),air,false,true,NONE),"not a different cursor");
        must((boolean)skip.invoke(obj,steps.get(0),air,false,true,NONE),"safe unsupported skip");
        must(!(boolean)skip.invoke(obj,steps.get(1),air,false,true,NONE),"future locked/reordered support must NOT be skipped");
        var stats=(RealtyBuild.Order)order.invoke(obj,"cancelled");
        must(stats.spent()==partialBefore.spent()&&stats.placed()==0&&stats.refund()==101L*n,"no phantom labor or debit");
        var prove=method(job,"proveFirstPlacement",int.class,BlockState.class);
        must(!(boolean)prove.invoke(obj,0,wire),"unbilled hole cannot prove a placement fee");
        advance.invoke(obj,false);advance.invoke(obj,false);
        var expected=(RealtyBuild.Order)order.invoke(obj,"cancelled");must(expected.spent()==202&&expected.placed()==2,"paid actual prefix");
        write.invoke(writer,obj);
        var good=NbtIo.readCompressed(file.toFile());
        must(good.getInt("version")==18&&good.getInt("supportBase")==oldTag.getInt("version")
                &&BitSet.valueOf(good.getLongArray("skippedUnsupported")).equals(BitSet.valueOf(new long[]{1}))
                &&!good.contains("skippedStock"),"separate v18 identity, not a stock skip");
        var restored=held.get(open.newInstance(file));must(restored!=null&&expected.equals(order.invoke(restored,"cancelled")),"correct ordinary/packed reload");
        while(field(job,"cursor").getInt(restored)<n)advance.invoke(restored,false);
        var end=(RealtyBuild.Order)order.invoke(restored,"completed_partial");
        must(end.refund()==101&&end.spent()==101L*(n-1)&&end.placed()==n-1,"only the actual missing component refunded");
        for(long invalid:new long[]{0L,2L,4L,8L}){
            var wrong=good.copy();wrong.putLongArray("skippedUnsupported",new long[]{invalid});NbtIo.writeCompressed(wrong,file.toFile());
            must(held.get(open.newInstance(file))==null,"reject empty / planned support / paid stone / cursor-overrun mask "+invalid);
        }
        var wrong=good.copy();wrong.putInt("version",good.getInt("supportBase"));NbtIo.writeCompressed(wrong,file.toFile());
        must(held.get(open.newInstance(file))==null,"unversioned mask rejected");
        wrong=good.copy();wrong.putInt("supportBase",18);NbtIo.writeCompressed(wrong,file.toFile());
        must(held.get(open.newInstance(file))==null,"nested or unknown base rejected");
    }
}

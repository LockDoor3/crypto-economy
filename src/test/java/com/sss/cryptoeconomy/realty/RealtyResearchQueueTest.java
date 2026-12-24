package com.sss.cryptoeconomy.realty;

import java.lang.reflect.*;
import java.util.*;
import java.nio.file.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;

public final class RealtyResearchQueueTest {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    private static Field field(Class<?> type,String n)throws Exception{var f=type.getDeclaredField(n);f.setAccessible(true);return f;}
    private static Method method(Class<?> type,String n,Class<?>... params)throws Exception{var f=type.getDeclaredMethod(n,params);f.setAccessible(true);return f;}
    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();var flag=Bootstrap.class.getDeclaredField("isBootstrapped");flag.setAccessible(true);flag.setBoolean(null,true);BuiltInRegistries.bootStrap();
        var dir=Files.createTempDirectory("realty-study-test-");
        try{verify(dir.resolve("small"),8);verify(dir.resolve("packed"),RealtyPackedPlan.THRESHOLD);}
        finally{try(var files=Files.list(dir)){for(Path p:files.toList())Files.deleteIfExists(p);}Files.delete(dir);}
        check(RealtyOrderTiming.isBuilding("waiting_obstacle"),"obstacle is a live order");
        var study=new RealtyBuild.MissingMaterial(Blocks.STONE,Items.STONE,5,0,5,64,100,true);
        check(study.depositable()==0&&RealtyMissingNotice.messages(List.of(study)).get(0).getString().contains("5"),"study rows cannot consume inventory");
        for(int h=15;h<=22;h++){int stride=Math.round(9*Math.min(1f,(h-4)/18f)),ink=Math.round(7*Math.min(1f,(h-4)/18f));
            int top=RealtySpeedLayout.labelTop(h,2,stride,ink);
            check(Math.abs(top-(h-top-stride-ink))<=1,"two row ink bounds centered");}
        System.out.println("Normal and packed: learned-first placement, out-of-order research, partial reload, exact money/materials, paused obstacle/no refund, no repeat private notices, and speed label alignment.");
    }
    private static void verify(Path file,int n)throws Exception{
        var storeType=Class.forName(RealtyBuild.class.getName()+"$Store");
        var jobType=Class.forName(RealtyBuild.class.getName()+"$Job");
        var open=storeType.getDeclaredConstructor(Path.class);open.setAccessible(true);
        var make=jobType.getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class);make.setAccessible(true);
        var write=method(storeType,"write",jobType);var saved=field(storeType,"job");var ranks=field(jobType,"research");
        var advance=method(jobType,"advance");var order=method(jobType,"order",String.class);var status=method(jobType,"activeStatus");
        var queue=RealtyResearchQueue.grouped(n,Map.of(Blocks.DIRT,2,Blocks.OAK_PLANKS,1));
        Block b0=queue.physical.get(0).block(),b1=queue.physical.get(1).block();
        var steps=new ArrayList<RealtyBuild.Step>();
        long total=0;int fixed=queue.physical.get(0).from();
        for(int i=0;i<n;i++){var b=i<fixed?Blocks.STONE:i<queue.physical.get(0).end()?b0:b1;
            long cost=b==Blocks.STONE?101L:b==b0?259L:334L;
            steps.add(new RealtyBuild.Step(new BlockPos(i%64,64,i/64),Blocks.AIR.defaultBlockState(),b.defaultBlockState(),cost,0));total+=cost;}
        check(queue.release(b->false)==queue,"no learning leaves the plan untouched");
        var job=make.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,false,total,steps,"Study",1L,100L,false,true,new RealtyPlacementRange(new BlockPos(32,64,32),200),0L,true);
        var store=open.newInstance(file);ranks.set(job,queue);
        for(int i=0;i<fixed;i++)advance.invoke(job);
        check(queue.unreleased(fixed),"locked tail cannot run before study");
        var released=queue.release(b->b==b1);
        for(int i=0;i<fixed;i++)check(queue.physicalIndex(i)==released.physicalIndex(i),"placed prefix invariant");
        check(steps.get(released.physicalIndex(fixed)).after().getBlock()==b1,"studying a later block does not wait for the first locked block");
        ranks.set(job,released);advance.invoke(job);write.invoke(store,job);
        check(NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.create(256L*1024*1024)).getIntOr("version",0)==14,"older code must reject rather than misread research ordering");
        var loaded=saved.get(open.newInstance(file));check(loaded!=null,"reload researched order");
        var bill=(RealtyBuild.Order)order.invoke(loaded,"paused");
        check(bill.placed()==fixed+1&&bill.spent()==fixed*101L+334L&&bill.refund()==total-bill.spent(),"exact debit/eligible refund after restart");
        var obstacles=method(jobType,"waitForObstacle",int.class);
        long spent=bill.spent();check((boolean)obstacles.invoke(loaded,100),"notify first obstruction");
        check(!(boolean)obstacles.invoke(loaded,120)&&"waiting_obstacle".equals(status.invoke(loaded)),"no chat spam");
        check(!field(jobType,"abort").getBoolean(loaded)&&field(jobType,"spent").getLong(loaded)==spent,"obstacle never settles or consumes");
        var round=(RealtyResearchQueue)ranks.get(loaded);
        var finalQ=round.release(b->true);ranks.set(loaded,finalQ);
        var seen=new HashSet<Integer>();
        for(int i=0;i<n;i++)check(seen.add(finalQ.physicalIndex(i)),"every physical step exactly once");
        for(int i=0;i<=fixed;i++)check(finalQ.physicalIndex(i)==round.physicalIndex(i),"later release preserves prefix");
        for(int i=fixed+1;i<n;i++)advance.invoke(loaded);
        var end=(RealtyBuild.Order)order.invoke(loaded,"completed");
        check(end.spent()==total&&end.refund()==0&&end.placed()==n,"all steps billed once");
    }
}

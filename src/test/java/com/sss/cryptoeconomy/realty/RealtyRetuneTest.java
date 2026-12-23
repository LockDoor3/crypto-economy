package com.sss.cryptoeconomy.realty;

import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import com.sss.cryptoexchange.economy.RealtyWallet.UpgradePayment;

public final class RealtyRetuneTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        field(Bootstrap.class,"isBootstrapped").setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var dir=Files.createTempDirectory("realty-retune-");
        try{
            heldFeeHeadroom();
            run(Files.createDirectory(dir.resolve("small")),6);
            previousFast(Files.createDirectory(dir.resolve("previous-fast")));
            run(Files.createDirectory(dir.resolve("packed")),4100);
        }finally{
            try(var files=Files.walk(dir)){for(var path:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);}
        }
    }

    private static void heldFeeHeadroom() throws Exception {
        var jc=nested("Job");
        var create=ctor(jc,UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,
                long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class,RealtySpeed.class);
        var pos=new BlockPos(0,64,0);
        long fee=com.sss.cryptoexchange.economy.RealtyWallet.ORDER_FEE_CENTS;
        long slow=RealtySpeed.SLOW.cents(), delta=RealtySpeed.NORMAL.cents()-slow;
        long base=Long.MAX_VALUE-fee;
        var order=method(jc,"order",String.class);
        Object job=create.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,false,base,
                List.of(new RealtyBuild.Step(pos,Blocks.AIR.defaultBlockState(),Blocks.STONE.defaultBlockState(),base,0)),
                "Held fee",1L,slow,false,true,new RealtyPlacementRange(pos,200),fee,true,RealtySpeed.SLOW);
        var paused=row(order.invoke(job,"paused_by_player"));
        check(paused.charged()==base&&paused.orderFeeSpent()==0&&Math.addExact(paused.charged(),delta)>base,
                "old check accepts speed increase while order fee is held");
        try {
            RealtyBuild.adjustedChargeWithFee(paused,delta);
            throw new AssertionError("over-limit final charge accepted");
        } catch(ArithmeticException expected) { }
        check(RealtyBuild.adjustedChargeWithFee(paused,-1)==Long.MAX_VALUE-1,"valid signed adjustment keeps exact held-fee headroom");
        field(jc,"feeCaptured").setBoolean(job,true);
        var captured=row(order.invoke(job,"paused_by_player"));
        check(captured.charged()==Long.MAX_VALUE&&RealtyBuild.adjustedChargeWithFee(captured,-1)==Long.MAX_VALUE-1,
                "already captured fee not added twice");
        System.out.println("Retune: held first-placement fee cannot push final charged cents beyond Long.MAX_VALUE.");
    }

    private static void previousFast(Path dir) throws Exception {
        var stone=Blocks.STONE.defaultBlockState();var air=Blocks.AIR.defaultBlockState();
        var steps=List.of(new RealtyBuild.Step(new BlockPos(0,64,0),air,stone,3_023,0),
                new RealtyBuild.Step(new BlockPos(1,64,0),air,stone,3_023,0));
        Class<?> jc=nested("Job"),sc=nested("Store");
        var factory=ctor(jc,UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,
                long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class,RealtySpeed.class);
        Object job=factory.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,true,6_046L,
                steps,"Previous tariff",1L,3_000L,false,true,
                new RealtyPlacementRange(new BlockPos(0,64,0),200),0L,true,RealtySpeed.FAST);
        method(jc,"advance").invoke(job);
        var file=dir.resolve("queue.dat"); var open=ctor(sc,Path.class);
        method(sc,"write",jc).invoke(open.newInstance(file),job);
        job=field(sc,"job").get(open.newInstance(file));
        check(job!=null,"previous fast tariff loads");
        var row=row(method(jc,"order",String.class).invoke(job,"paused_by_player"));
        check(row.charged()==6_046&&row.spentLabor()==3_000&&row.plannedLabor()==6_000
                &&row.refund()==3_023,"previous fast order isn't repriced by the new menu rate");
    }

    @SuppressWarnings("unchecked")
    private static void run(Path dir,int size) throws Exception {
        var file=dir.resolve("queue.dat");var id=UUID.randomUUID();var owner=UUID.randomUUID();
        var stone=Blocks.STONE.defaultBlockState();var air=Blocks.AIR.defaultBlockState();
        var steps=new ArrayList<RealtyBuild.Step>();
        long normal=RealtySpeed.NORMAL.cents(),slow=RealtySpeed.SLOW.cents(),fast=RealtySpeed.FAST.cents();
        for(int i=0;i<size;i++)steps.add(new RealtyBuild.Step(new BlockPos(i%73,64,i/73),i<2?stone:air,
                i<2?air:stone,i<2?10:normal+23,i<2?10:0));
        long initial=20L+(size-2L)*(normal+23);
        Class<?> jc=nested("Job"),sc=nested("Store"),tc=nested("Retune");
        var create=ctor(jc,UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,
                long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class,RealtySpeed.class);
        Object job=create.newInstance(id,owner,Level.OVERWORLD,false,initial,steps,"Retune",1L,normal,true,true,
                new RealtyPlacementRange(new BlockPos(0,64,0),200),0L,true,RealtySpeed.NORMAL);
        var append=ctor(tc,UUID.class,RealtySpeed.class,int.class,int.class,int.class,long.class,long.class,boolean.class);
        var changes=field(jc,"retunes");var write=method(sc,"write",jc);
        var open=ctor(sc,Path.class);var saved=field(sc,"job");
        var accept=method(RealtyBuild.class,"resolveRetune",MinecraftServer.class,sc,jc,UpgradePayment.class);
        var advance=method(jc,"advance");var order=method(jc,"order",String.class);
        for(int i=0;i<3;i++)advance.invoke(job);
        field(jc,"manualPause").setBoolean(job,true);
        var store=open.newInstance(file);
        ((List<Object>)changes.get(job)).add(append.newInstance(UUID.randomUUID(),RealtySpeed.SLOW,3,1,size-3,normal,slow,false));
        write.invoke(store,job);store=open.newInstance(file);job=saved.get(store);
        check(job!=null&&field(jc,"manualPause").getBoolean(job),"intent reloads paused");
        check(row(order.invoke(job,"speed_pending")).charged()==initial,"pending refund is not counted yet");
        check((boolean)accept.invoke(null,null,store,job,UpgradePayment.APPLIED),"refunded slowdown applies");
        long reduced=initial-(size-3L)*(normal-slow);
        check(row(order.invoke(job,"paused_by_player")).charged()==reduced&&field(jc,"manualPause").getBoolean(job),"only remaining labor is credited");
        advance.invoke(job);
        var partial=row(order.invoke(job,"cancelled"));
        check(partial.spent()==20+46+normal+slow&&partial.refund()==reduced-partial.spent(),"mixed rate spend and cancellation");
        var history=RealtyOrderHistory.open(dir.resolve("history"),owner);
        var materials=(RealtyOrderMaterials.Accumulator)field(jc,"materials").get(job);
        history.record(partial,materials.snapshot());
        check(partial.equals(RealtyOrderHistory.open(dir.resolve("history"),owner).find(id)),"signed adjustment survives history");
        ((List<Object>)changes.get(job)).add(append.newInstance(UUID.randomUUID(),RealtySpeed.FAST,4,2,size-4,slow,fast,false));
        write.invoke(store,job);store=open.newInstance(file);job=saved.get(store);
        check(job!=null&&(boolean)accept.invoke(null,null,store,job,UpgradePayment.APPLIED),"prior refunded receipt recovered");
        check((boolean)accept.invoke(null,null,store,job,UpgradePayment.APPLIED),"confirmed acceleration after slowdown");
        advance.invoke(job);
        var after=row(order.invoke(job,"cancelled"));
        check(after.charged()==reduced+(size-4L)*(fast-slow)&&after.spentLabor()==normal+slow+fast
                &&after.refund()==after.charged()-after.spent()&&field(jc,"manualPause").getBoolean(job),
                "second adjustment does not reprice completed labor or resume the order");
        System.out.println("Retune: signed refunds, debit, checkpoint, and mixed rates passed for "+size+" cells.");
    }

    private static RealtyBuild.Order row(Object value){return (RealtyBuild.Order)value;}
    private static Class<?> nested(String name)throws Exception{return Class.forName(RealtyBuild.class.getName()+"$"+name);}
    private static Field field(Class<?> clazz,String name)throws Exception{var v=clazz.getDeclaredField(name);v.setAccessible(true);return v;}
    private static Method method(Class<?> clazz,String name,Class<?>...types)throws Exception{var v=clazz.getDeclaredMethod(name,types);v.setAccessible(true);return v;}
    private static Constructor<?> ctor(Class<?> clazz,Class<?>...types)throws Exception{var v=clazz.getDeclaredConstructor(types);v.setAccessible(true);return v;}
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}

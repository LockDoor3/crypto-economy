package com.sss.cryptoeconomy.realty;

import java.lang.reflect.*;
import java.util.*;
import java.io.RandomAccessFile;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/** A real 2.5m-cell plan through Store.write and its restart/reconciliation reader, no live world or wallet. */
public final class RealtyPackedCheckpointTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        Field ready=Bootstrap.class.getDeclaredField("isBootstrapped"); ready.setAccessible(true);ready.setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var dir=Files.createTempDirectory("realty-packed-checkpoint-");
        try {run(dir);} finally {
            try(var files=Files.list(dir)){for(Path p:files.toList())Files.deleteIfExists(p);}
            Files.deleteIfExists(dir);
        }
    }
    private static void run(Path dir) throws Exception {
        int n=2_500_000;
        long original=64L<<20;
        check(RealtyPackedPlan.fileLimit(4096)==original && RealtyPackedPlan.fileLimit(n)==original,
                "default/legacy files retain their existing limit");
        check(RealtyPackedPlan.fileLimit(n+1)==original+12L
                && RealtyPackedPlan.fileLimit(25_000_000)==original+12L*22_500_000
                && RealtyPackedPlan.fileLimit(250_000_000)==original+12L*247_500_000
                && RealtyPackedPlan.fileLimit(250_000_000)>Integer.MAX_VALUE,
                "opt-in large jobs have precisely enough extra room for their step records");
        long rate=900, fee=10_000, cost=rate+50, total=10+(n-1L)*cost;
        var range=new RealtyPlacementRange(new BlockPos(0,64,0),200);
        var plan=new RealtyPackedPlan(n);
        var air=Blocks.AIR.defaultBlockState(); var stone=Blocks.STONE.defaultBlockState();
        for(int i=0;i<n;i++) {
            var pos=new BlockPos(i%200-100,64+(i/40000)-31,i/200%200-100);
            plan.setStep(i,pos,i==0?stone:air,i==0?air:stone,i==0?10:cost,i==0?10:0);
        }
        plan.freeze();
        Class<?> storeClass=Class.forName(RealtyBuild.class.getName()+"$Store");
        Class<?> jobClass=Class.forName(RealtyBuild.class.getName()+"$Job");
        var storeCtor=storeClass.getDeclaredConstructor(Path.class);storeCtor.setAccessible(true);
        var jobCtor=jobClass.getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,
                String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class);
        jobCtor.setAccessible(true); var write=storeClass.getDeclaredMethod("write",jobClass);write.setAccessible(true);
        var saved=storeClass.getDeclaredField("job");saved.setAccessible(true);
        var healthy=storeClass.getDeclaredField("healthy");healthy.setAccessible(true);
        var clear=storeClass.getDeclaredMethod("clear");clear.setAccessible(true);
        var advance=jobClass.getDeclaredMethod("advance");advance.setAccessible(true);
        var prove=jobClass.getDeclaredMethod("proveFirstPlacement",int.class,net.minecraft.world.level.block.state.BlockState.class);
        prove.setAccessible(true); var order=jobClass.getDeclaredMethod("order",String.class);order.setAccessible(true);
        var captured=jobClass.getDeclaredField("feeCaptured");captured.setAccessible(true);
        var materials=jobClass.getDeclaredField("materials");materials.setAccessible(true);
        var request=UUID.randomUUID();var owner=UUID.randomUUID(); Path file=dir.resolve("queue.dat"), sidecar=dir.resolve("queue.dat.plan");
        Object job=jobCtor.newInstance(request,owner,Level.OVERWORLD,false,total,plan,"Big",10L,rate,true,true,range,fee,true);
        Object store=storeCtor.newInstance(file); long start=System.nanoTime();plan.prepare(dir,request);
        long prepared=System.nanoTime();write.invoke(store,job);long published=System.nanoTime();
        long bytes=Files.size(sidecar);
        check(bytes>12L*n&&bytes<12L*n+4096&&Files.size(file)<1024,"bounded split files");
        var expectedTime=FileTime.fromMillis(1415990000000L);Files.setLastModifiedTime(sidecar,expectedTime);
        advance.invoke(job);advance.invoke(job);
        check((boolean)prove.invoke(job,1,stone),"real placement proof");
        write.invoke(store,job); check(Files.getLastModifiedTime(sidecar).equals(expectedTime),"cursor write rewrote immutable file");
        var tag=NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.create(256L*1024*1024));check(tag.getIntOr("version",0)==6&&tag.getIntOr("count",0)==n&&tag.getIntOr("feePlacementProof",0)==1,"versioned manifest");
        // Simulate an independently durable cursor half-way through this immutable plan without 1.25m reflection calls.
        int progress=n/2;tag.putInt("cursor",progress);NbtIo.writeCompressed(tag,file);
        job=null;plan=null;store=null;
        long read=System.nanoTime(); Object recoveredStore=storeCtor.newInstance(file);long recovered=System.nanoTime();
        Object recoveredJob=saved.get(recoveredStore);check(recoveredJob!=null,"maximum plan did not reload");
        captured.set(recoveredJob,true);
        var result=(RealtyBuild.Order)order.invoke(recoveredJob,"cancelled");
        check(result.blocks()==n&&result.placed()==progress&&result.clearsDone()==1&&result.orderFeeSpent()==fee&&
              result.spent()==10L+(progress-1L)*cost+fee&&result.refund()==(n-progress)*cost,"partial totals/refund");
        var summary=((RealtyOrderMaterials.Accumulator)materials.get(recoveredJob)).snapshot();
        check(summary.matches(result)&&summary.rows().size()==1&&summary.rows().get(0).spentCents()==(progress-1L)*50,"frozen per-item accounting");
        System.out.printf(Locale.ROOT,"2.5m steps: %,d-byte plan; %,d-byte manifest; %.0fms background creation, %.0fms publish, %.0fms background full reload.%n",
            bytes,Files.size(file),(prepared-start)/1e6,(published-prepared)/1e6,(recovered-read)/1e6);
        check(!RealtyBuild.packedCheckpointDue(progress,progress,0,5000)
                && !RealtyBuild.packedCheckpointDue(progress,progress-1,0,2399)
                && RealtyBuild.packedCheckpointDue(progress,progress-1,Integer.MAX_VALUE-100,Integer.MIN_VALUE+2299),
                "periodic save only when advanced, with wrap-safe cadence");
        var persist=RealtyBuild.class.getDeclaredMethod("persistProgress",storeClass,jobClass,boolean.class,
                java.util.function.BooleanSupplier.class);persist.setAccessible(true);
        var abort=jobClass.getDeclaredField("abort");abort.setAccessible(true);abort.set(recoveredJob,true);
        var terminal=jobClass.getDeclaredField("checkpoint");terminal.setAccessible(true);
        advance.invoke(recoveredJob);
        try {
            persist.invoke(null,recoveredStore,recoveredJob,true,(java.util.function.BooleanSupplier)()->false);
            throw new AssertionError("failed world save must stop the terminal checkpoint");
        } catch(InvocationTargetException expected) {
            check(expected.getCause() instanceof java.io.IOException,"clear failure on unsuccessful flush");
        }
        check(!terminal.getBoolean(recoveredJob) && NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.create(256L*1024*1024)).getIntOr("cursor",0)==progress,
                "failed flush changes neither recoverable cursor nor settlement state");
        persist.invoke(null,recoveredStore,recoveredJob,false,(java.util.function.BooleanSupplier)()->true);
        var periodic=NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.create(256L*1024*1024));
        check(periodic.getIntOr("cursor",0)==progress+1 && !periodic.getBooleanOr("checkpoint",false),"successful periodic save records only progress");
        persist.invoke(null,recoveredStore,recoveredJob,true,(java.util.function.BooleanSupplier)()->{
            throw new AssertionError("already durable prefix should not trigger another world save");
        });
        var canceled=NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.create(256L*1024*1024));
        check(canceled.getBooleanOr("checkpoint",false) && canceled.getBooleanOr("abort",false) && canceled.getIntOr("cursor",0)==progress+1
                && Files.getLastModifiedTime(sidecar).equals(expectedTime), "terminal settlement reuses exact durable prefix/immutable plan");
        try(var data=new RandomAccessFile(sidecar.toFile(),"rw")){ data.seek(data.length()-1);int v=data.read();data.seek(data.length()-1);data.write(v^1);}
        Object broken=storeCtor.newInstance(file);check(!(boolean)healthy.get(broken)&&saved.get(broken)==null,"damaged plan must not authorize work");
        check(Files.exists(file)&&Files.exists(sidecar),"damaged plan must stay available for recovery");
        clear.invoke(recoveredStore);check(!Files.exists(file)&&!Files.exists(sidecar),"clear removes manifest and plan");
    }
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}

package com.sss.cryptoeconomy.realty;

import java.lang.reflect.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Native immutable-state and checkpoint fixtures; never mutates the input manifest. */
public final class RealtyDependencyOrderTest {
    private static int checks;
    private static void must(boolean v,String s){checks++;if(!v)throw new AssertionError(s);}
    private static Class<?> jobType,storeType;
    private static Field f(Class<?> c,String s)throws Exception{var v=c.getDeclaredField(s);v.setAccessible(true);return v;}
    private static Method m(Class<?> c,String s,Class<?>... t)throws Exception{var v=c.getDeclaredMethod(s,t);v.setAccessible(true);return v;}
    private static Constructor<?> storeCtor;
    private static BlockState sign(Direction d){return Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,d);}
    private static RealtyBuild.Step cell(BlockPos p,BlockState s,long cost){return new RealtyBuild.Step(p,Blocks.AIR.defaultBlockState(),s,cost,0);}
    private static List<RealtyBuild.Step> chain(){
        var a=new BlockPos(0,1,1);var b=new BlockPos(1,1,1);var c=new BlockPos(1,1,0);var support=new BlockPos(2,1,0);
        return new ArrayList<>(List.of(cell(support,Blocks.STONE.defaultBlockState(),101),cell(a,sign(Direction.WEST),102),cell(b,sign(Direction.SOUTH),103),cell(c,sign(Direction.WEST),104)));
    }
    private static void basic(){
        var p=chain();var sorted=RealtyDependencyOrder.orderNew(p,RealtyResearchQueue.EMPTY);
        must(List.of(p.get(0),p.get(3),p.get(2),p.get(1)).equals(sorted),"new plan sorts full legal chain");
        must(p.equals(chain()),"new plan leaves original immutable input alone");
        var packed=RealtyPackedPlan.fromSorted(p);
        must(sorted.equals(RealtyDependencyOrder.orderNew(packed,RealtyResearchQueue.EMPTY)),"packed and eager topological order same");

        var queue=RealtyResearchQueue.grouped(p.size(),Map.of(Blocks.OAK_WALL_SIGN,3));
        must(RealtyDependencyOrder.orderNew(p,queue).equals(sorted),"same locked item run sorts internally");
        var dep=new RealtyDependencyOrder();var locked=queue;
        java.util.function.IntFunction<RealtyBuild.Step> at=i->p.get(dep.slot(i));
        must(dep.check(1,2,p.size(),locked,at)==RealtyDependencyOrder.Decision.INVALID,"locked future support cannot move");
        queue=queue.release(b->b==Blocks.OAK_WALL_SIGN);
        must(dep.check(1,2,p.size(),queue,at)==RealtyDependencyOrder.Decision.READY,"released dependency");
        dep.add(1,2);
        must(dep.check(1,3,p.size(),queue,at)==RealtyDependencyOrder.Decision.READY,"second dependency");
        dep.add(1,3);
        must(at.apply(0).equals(p.get(0))&&at.apply(1).equals(p.get(3)),"paid prefix immutable and current deepest support");
        var loaded=RealtyDependencyOrder.load(dep.save(),1,p.size(),queue,p::get);
        for(int i=0;i<p.size();i++)must(loaded.slot(i)==dep.slot(i)&&loaded.logical(loaded.slot(i))==i,"permutation and reverse");
        dep.undoLast();must(at.apply(1).equals(p.get(2))&&at.apply(3).equals(p.get(3)),"rollback only tentative swap");
        must(dep.check(1,3,p.size(),queue,at)==RealtyDependencyOrder.Decision.READY,"safe retry after failed publication");
        expectInvalid(()->RealtyDependencyOrder.load(new long[]{2L<<32|3L},1,p.size(),RealtyResearchQueue.EMPTY,p::get),"cannot reorder future unrelated cursor");
        expectInvalid(()->RealtyDependencyOrder.load(new long[]{1L<<32|3L},1,p.size(),RealtyResearchQueue.EMPTY,p::get),"unrelated future step rejected");

        var a=cell(new BlockPos(0,1,0),sign(Direction.WEST),13);var b=cell(new BlockPos(1,1,0),sign(Direction.EAST),14);
        var cycle=List.of(a,b);var w=new RealtyDependencyOrder();
        java.util.function.IntFunction<RealtyBuild.Step> circular=i->cycle.get(w.slot(i));
        must(w.check(0,1,2,RealtyResearchQueue.EMPTY,circular)==RealtyDependencyOrder.Decision.READY,"cycle initial deferral harmless");
        w.add(0,1);
        must(w.check(0,1,2,RealtyResearchQueue.EMPTY,circular)==RealtyDependencyOrder.Decision.CYCLE,"cycle bounded");
        var reloaded=RealtyDependencyOrder.load(w.save(),0,2,RealtyResearchQueue.EMPTY,cycle::get);
        must(reloaded.check(0,1,2,RealtyResearchQueue.EMPTY,i->cycle.get(reloaded.slot(i)))==RealtyDependencyOrder.Decision.CYCLE,"cycle remains bounded after restart");
        must(!RealtyDependencyOrder.depends(a,cell(b.pos(),Blocks.WATER.defaultBlockState(),14)),"water is not wall-sign support");
    }
    private interface Checked {void run()throws Exception;}
    private static void expectInvalid(Checked op,String why){
        try{op.run();}catch(IllegalArgumentException ex){checks++;return;}catch(Exception ex){throw new AssertionError(ex);}
        throw new AssertionError(why);
    }
    private static int cursor(Object j)throws Exception{return f(jobType,"cursor").getInt(j);}
    private static Object open(Path file)throws Exception{
        var store=storeCtor.newInstance(file);must(f(storeType,"healthy").getBoolean(store),"valid copied manifest reload");
        return store;
    }
    private static Object getJob(Object store)throws Exception{
        var j=f(storeType,"job").get(store);must(j!=null,"job loaded");return j;
    }
    private static RealtyBuild.Step step(Object j,int i)throws Exception{return (RealtyBuild.Step)m(jobType,"stepAt",int.class).invoke(j,i);}
    private static RealtyBuild.Order order(Object j)throws Exception{return (RealtyBuild.Order)m(jobType,"order",String.class).invoke(j,"paused_by_player");}
    @SuppressWarnings("unchecked")
    private static void actualBase(Path source,Path dest)throws Exception{
        var sourcePlan=source.resolveSibling(source.getFileName()+".plan");
        var planFile=dest.resolveSibling(dest.getFileName()+".plan");
        Files.copy(source,dest);Files.copy(sourcePlan,planFile);
        var original=Files.readAllBytes(dest);var originalPlan=Files.readAllBytes(planFile);
        var store=open(dest);var j=getJob(store);
        int start=cursor(j);var baseline=order(j);
        must(start==390962&&baseline.placed()==390942&&baseline.blocks()==406350,"exact player's saved prefix and skip count");
        var raw=(List<RealtyBuild.Step>)f(jobType,"steps").get(j);
        var originalPrefix=new HashMap<Integer,RealtyBuild.Step>();
        for(int i:new int[]{0,start-3,start-2,start-1})originalPrefix.put(i,step(j,i));
        var index=(RealtyAttachmentSupport.Index)f(jobType,"attachmentSupports").get(j);
        var dep=(RealtyDependencyOrder)f(jobType,"dependencies").get(j);
        var research=(RealtyResearchQueue)f(jobType,"research").get(j);
        var initial=step(j,start);must(initial.pos().equals(new BlockPos(-227,24,978)),"exact blocked cell");
        int future=index.plannedIndex(new BlockPos(-226,24,978));
        must(future==390965,"exact dependency saved in plan");
        var pending=RealtyDependencyOrder.Decision.READY;
        final Object initialJob=j;
        must(dep.check(start,future,raw.size(),research,i->{try{return step(initialJob,i);}catch(Exception e){throw new RuntimeException(e);}})==pending,"safe tentative migration");
        dep.add(start,future);
        // Interrupted process before publication must reload the old prefix and old head.
        must(Arrays.equals(original,Files.readAllBytes(dest)),"no file change before atomic publication");
        var stale=getJob(open(dest));
        must(step(stale,start).equals(initial)&&order(stale).equals(baseline),"interrupted migration old checkpoint intact");
        dep.undoLast();must(step(j,start).equals(initial),"rollback first tentative migration");
        var write=m(storeType,"write",jobType);var advance=m(jobType,"advance");
        int swaps=0,reloads=0,steps=0;
        var seen=new HashSet<BlockPos>();
        long sum=0;
        for(int i=start;i<raw.size();){
            var row=step(j,i);boolean deferred=false;
            var first=RealtyAttachmentSupport.direction(row.after());var second=RealtyAttachmentSupport.secondDirection(row.after());
            for(var dir:new Direction[]{first,second}){
                if(dir==null)continue;
                int p=index.plannedIndex(row.pos().relative(dir));
                if(p<0)continue;
                int at=dep.logical(research.logicalIndex(p));
                if(at<=i)continue;
                final Object movingJob=j;
                var verdict=dep.check(i,at,raw.size(),research,k->{try{return step(movingJob,k);}catch(Exception e){throw new RuntimeException(e);}});
                must(verdict==RealtyDependencyOrder.Decision.READY,"actual Base future dependency not circular or locked at "+row.pos());
                var before=order(j);dep.add(i,at);swaps++;write.invoke(store,j);
                must(before.equals(order(j)),"journal does not change order money, cursor or identity");
                must(Arrays.equals(originalPlan,Files.readAllBytes(planFile)),"original immutable sidecar preserved");
                // Reload every migration from the actual versioned native Store, not a mock.
                store=open(dest);j=getJob(store);reloads++;must(order(j).equals(before),"restart preserves exact financial status");
                dep=(RealtyDependencyOrder)f(jobType,"dependencies").get(j);research=(RealtyResearchQueue)f(jobType,"research").get(j);
                for(var entry:originalPrefix.entrySet())must(step(j,entry.getKey()).equals(entry.getValue()),"paid prefix unchanged");
                deferred=true;break;
            }
            if(deferred)continue;
            must(seen.add(row.pos()),"each remaining physical target considered once");
            sum=Math.addExact(sum,row.cost());
            advance.invoke(j);i++;steps++;
            // The test simulates accounted placement in private data, not a change to the user's world.
        }
        write.invoke(store,j);store=open(dest);j=getJob(store);
        var complete=order(j);
        must(steps==15388&&cursor(j)==raw.size()&&seen.size()==steps,"all actual suffix cells traversed exactly once");
        must(complete.spent()-baseline.spent()==sum&&complete.placed()-baseline.placed()==steps,"no duplicate/refunded costs");
        must(complete.id().equals(baseline.id())&&complete.charged()==baseline.charged()&&complete.refund()==baseline.refund()-sum,"captured order identity and balance unchanged");
        must(Arrays.equals(originalPlan,Files.readAllBytes(planFile))&&Arrays.equals(original,Files.readAllBytes(source)),"source and original sidecar untouched");
        System.out.println("Actual Base fixture: "+steps+" remaining cells, "+swaps+" swaps, "+reloads+" successful native manifest reloads.");
    }
    private static void syntheticStore(Path temp,boolean packed)throws Exception{
        var original=chain();var rows=new ArrayList<>(original);
        if(packed)for(int i=0;i<RealtyPackedPlan.THRESHOLD;i++)
            rows.add(cell(new BlockPos(10+i%80,1,10+i/80),Blocks.STONE.defaultBlockState(),101));
        long total=0;for(var step:rows)total=Math.addExact(total,step.cost());
        var ctor=jobType.getDeclaredConstructor(UUID.class,UUID.class,net.minecraft.resources.ResourceKey.class,boolean.class,
                long.class,List.class,String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class);
        ctor.setAccessible(true);
        var j=ctor.newInstance(UUID.randomUUID(),UUID.randomUUID(),net.minecraft.world.level.Level.OVERWORLD,false,total,rows,"synthetic",2L,100L,false,true,
                new RealtyPlacementRange(new BlockPos(0,1,0),500),0L,true);
        var path=temp.resolve(packed?"packed.dat":"inline.dat");var store=storeCtor.newInstance(path);
        var write=m(storeType,"write",jobType);var advance=m(jobType,"advance");
        var persist=m(RealtyBuild.class,"persistProgress",storeType,jobType,boolean.class,java.util.function.BooleanSupplier.class);
        write.invoke(store,j);
        var oldBytes=Files.readAllBytes(path);
        var planPath=path.resolveSibling(path.getFileName()+".plan");
        var frozen=packed?Files.readAllBytes(planPath):new byte[0];
        advance.invoke(j);
        var dep=(RealtyDependencyOrder)f(jobType,"dependencies").get(j);
        dep.add(1,2);
        // Failed world-prefix flush must not publish the swap or claim the advancing cursor.
        boolean rejected=false;
        try{persist.invoke(null,store,j,false,(java.util.function.BooleanSupplier)()->false);}
        catch(InvocationTargetException ex){rejected=ex.getCause() instanceof java.io.IOException;}
        must(rejected&&Arrays.equals(oldBytes,Files.readAllBytes(path)),"no publication on failed world save");
        dep.undoLast();must(step(j,1).equals(rows.get(1)),"failed commit restores old head");
        dep.add(1,2);
        persist.invoke(null,store,j,false,(java.util.function.BooleanSupplier)()->true);
        store=open(path);j=getJob(store);must(cursor(j)==1&&step(j,1).equals(rows.get(2)),"first swap and paid prefix survived");
        dep=(RealtyDependencyOrder)f(jobType,"dependencies").get(j);
        dep.add(1,3);
        persist.invoke(null,store,j,false,(java.util.function.BooleanSupplier)()->true);
        store=open(path);j=getJob(store);
        must(cursor(j)==1&&step(j,0).equals(rows.get(0))&&step(j,1).equals(rows.get(3)),"second swap durable; already paid step untouched");
        var initial=order(j);must(initial.spent()==rows.get(0).cost(),"exact spent prefix");
        var visited=new HashSet<BlockPos>();visited.add(step(j,0).pos());
        while(cursor(j)<rows.size()){
            must(visited.add(step(j,cursor(j)).pos()),"unique physical row");
            advance.invoke(j);
        }
        persist.invoke(null,store,j,false,(java.util.function.BooleanSupplier)()->true);
        j=getJob(open(path));var end=order(j);
        must(end.charged()==total&&end.spent()==total&&end.refund()==0&&end.placed()==rows.size(),"exact final accounting");
        if(packed)must(Arrays.equals(frozen,Files.readAllBytes(planPath)),"original packed plan byte-identical across every migration");
    }
    public static void main(String[] args)throws Exception{
        PortRealtyBootstrap.prepare();SharedConstants.tryDetectVersion();
        var boot=Bootstrap.class.getDeclaredField("isBootstrapped");boot.setAccessible(true);boot.setBoolean(null,true);BuiltInRegistries.bootStrap();
        for(var block:List.of(Blocks.STONE,Blocks.AIR,Blocks.WATER,Blocks.OAK_WALL_SIGN))
            for(var state:block.getStateDefinition().getPossibleStates())state.initCache();
        basic();
        jobType=Class.forName(RealtyBuild.class.getName()+"$Job");
        storeType=Class.forName(RealtyBuild.class.getName()+"$Store");
        storeCtor=storeType.getDeclaredConstructor(Path.class);storeCtor.setAccessible(true);
        var synthetic=Files.createTempDirectory("realty-order-native-fixtures");
        try{syntheticStore(synthetic,false);syntheticStore(synthetic,true);}
        finally{try(var files=Files.list(synthetic)){for(var q:files.toList())Files.delete(q);}Files.delete(synthetic);}
        if(args.length==1){
            var temp=Files.createTempDirectory("realty-dependency-base-copy");
            try{actualBase(Path.of(args[0]),temp.resolve("private.dat"));}
            finally{try(var files=Files.list(temp)){for(var p:files.toList())Files.delete(p);}Files.delete(temp);}
        }
        System.out.println("RealtyDependencyOrderTest PASS: "+checks+" checks.");
    }
}

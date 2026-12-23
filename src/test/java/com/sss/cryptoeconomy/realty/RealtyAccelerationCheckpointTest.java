package com.sss.cryptoeconomy.realty;

import java.lang.reflect.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.MinecraftServer;
import com.sss.cryptoexchange.economy.RealtyWallet.UpgradePayment;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public final class RealtyAccelerationCheckpointTest {
    private static final long OLD = 100, NEW = 500, UNIT = 23, REPLACE = 10;
    private static final Class<?> JOB=nested("Job"), STORE=nested("Store"), UPGRADE=nested("SpeedUpgrade");
    private static final UUID OWNER = UUID.randomUUID();

    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        field(Bootstrap.class,"isBootstrapped").setBoolean(null,true);
        BuiltInRegistries.bootStrap();
        var dir = Files.createTempDirectory("realty-speed-checkpoint-");
        try {
            fixture(dir.resolve("small"), 6, 3, false);
            fixture(dir.resolve("packed"), 4100, 3, false);
            fixture(dir.resolve("while-clearing"), 6, 1, false);
            fixture(dir.resolve("unanchored-legacy"), 6, 3, true);
        } finally {
            // Generated test directories only; do not touch Prism or world saves.
            try (var files=Files.walk(dir)) {
                for(var path:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);
            }
        }
        System.out.println("Acceleration keeps mixed-rates, materials and refunds exact through paused checkpoint/reload.");
    }

    private static void fixture(Path dir,int size,int upgradesAt,boolean legacy) throws Exception {
        Files.createDirectory(dir);
        var file=dir.resolve("queue.dat");
        var planFile=file.resolveSibling(file.getFileName()+".plan");
        var id=UUID.randomUUID();
        var range=legacy?null:new RealtyPlacementRange(new BlockPos(0,64,0),200);
        var air=Blocks.AIR.defaultBlockState();var stone=Blocks.STONE.defaultBlockState();
        var steps=new ArrayList<RealtyBuild.Step>();
        for(int i=0;i<size;i++){
            boolean clearing=i<2;
            var target=new BlockPos(i%73,64,i/73);
            steps.add(new RealtyBuild.Step(target,clearing?stone:air,clearing?air:stone,
                    clearing?REPLACE:OLD+UNIT,clearing?REPLACE:0));
        }
        long base=2*REPLACE+(size-2L)*(OLD+UNIT);
        int originalPlaced=Math.max(0,upgradesAt-2);
        long oldSpent=Math.min(upgradesAt,2)*REPLACE+originalPlaced*(OLD+UNIT);
        long extra=(size-2L-originalPlaced)*(NEW-OLD);
        Object job=ctor(JOB,UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,String.class,
                long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class)
                .newInstance(id,OWNER,Level.OVERWORLD,false,base,steps,"Acceleration",1L,OLD,true,true,range,0L,!legacy);
        var advance=method(JOB,"advance");var order=method(JOB,"order",String.class);
        var status=method(JOB,"activeStatus");var upgrade=field(JOB,"upgrade");var pause=field(JOB,"manualPause");
        var mats=field(JOB,"materials");var write=method(STORE,"write",JOB);
        var saved=field(STORE,"job");var open=ctor(STORE,Path.class);
        for(int i=0;i<upgradesAt;i++)advance.invoke(job);
        pause.setBoolean(job,true);
        field(JOB,"funded").setBoolean(job,true);
        check((boolean)method(JOB,"canAccelerate").invoke(job),"funded manual pause with known ordinary rate qualifies");
        Object writer=open.newInstance(file);
        write.invoke(writer,job);
        byte[] packed=Files.exists(planFile)?Files.readAllBytes(planFile):null;
        check((size>=RealtyPackedPlan.THRESHOLD)==(packed!=null),"exercise both on-disk encodings");
        var original=cast(order.invoke(job,status.invoke(job)));
        check(original.spent()==oldSpent && original.spentLabor()==originalPlaced*OLD,"original partial accounting");

        var setUpgrade=ctor(UPGRADE,int.class,int.class,boolean.class);
        var resolve=method(RealtyBuild.class,"resolveUpgrade",MinecraftServer.class,STORE,JOB,UpgradePayment.class);
        upgrade.set(job,setUpgrade.newInstance(upgradesAt,originalPlaced,false));
        write.invoke(writer,job);
        writer=open.newInstance(file);job=saved.get(writer);
        check(job!=null&&pause.getBoolean(job)&&upgrade.get(job)!=null,"pending debit survives restart while paused");
        check((field(JOB,"range").get(job)==null)==legacy,"upgrade preserves old unanchored distance rule");
        var pending=cast(order.invoke(job,status.invoke(job)));
        check(pending.charged()==base&&pending.spent()==oldSpent,"saving pending intent alone is not a debit");
        if(packed!=null)check(java.util.Arrays.equals(packed,Files.readAllBytes(planFile)),"pending upgrade doesn't rewrite packed steps");

        // Code receives a simulated typed wallet answer; prefix was already saved so recovery needs no live world.
        check("speed_pending".equals(resolve.invoke(null,null,writer,job,UpgradePayment.UNAVAILABLE))
                &&upgrade.get(job)!=null&&pause.getBoolean(job),"unreadable wallet cannot discard pending intent");
        check("funds_or_wallet".equals(resolve.invoke(null,null,writer,job,UpgradePayment.ABSENT))
                &&upgrade.get(job)==null&&pause.getBoolean(job),"proved absence removes pending intent but not pause");
        writer=open.newInstance(file);job=saved.get(writer);
        check(job!=null&&pause.getBoolean(job)&&upgrade.get(job)==null,"no speed activation after no-debit recovery");
        upgrade.set(job,setUpgrade.newInstance(upgradesAt,originalPlaced,false));
        write.invoke(writer,job);
        check("speed_upgraded".equals(resolve.invoke(null,null,writer,job,UpgradePayment.APPLIED)),
                "confirmed paid upgrade is saved without resuming");
        writer=open.newInstance(file);job=saved.get(writer);
        check(job!=null&&pause.getBoolean(job)&&upgrade.get(job)!=null,"confirmed speed survives restart, pause remains");
        check("speed_pending".equals(resolve.invoke(null,null,writer,job,UpgradePayment.ABSENT))
                &&!cast(order.invoke(job,status.invoke(job))).fast(),"applied checkpoint alone cannot prove payment");
        check("speed_upgraded".equals(resolve.invoke(null,null,writer,job,UpgradePayment.APPLIED)),
                "matching exact payment makes recovered speed usable");
        var applied=cast(order.invoke(job,status.invoke(job)));
        check(applied.charged()==base+extra&&applied.spent()==oldSpent&&applied.refund()==base+extra-oldSpent,
                "only remaining placement labor paid; nothing retroactive");
        check(applied.plannedLabor()==(size-2L)*OLD+extra&&applied.spentLabor()==originalPlaced*OLD,
                "quote and actual know the old/new labor split");
        check(applied.fast()&&"paused_by_player".equals(applied.status()),"upgraded order stays manually paused");
        var pace=(RealtyBuildPace)field(JOB,"pace").get(job);
        check(pace.dispatch(100)==2&&pace.dispatch(101)==3,"ordinary tier resumes with fast speed 50/s, not accumulated allowance");
        if(packed!=null)check(java.util.Arrays.equals(packed,Files.readAllBytes(planFile)),"paid marker doesn't rewrite packed steps");

        // Resume manually in this isolated data fixture, finish one additional solid, then snapshot cancellation.
        pause.setBoolean(job,false);
        for(int i=upgradesAt;i<=Math.max(2,upgradesAt);i++)advance.invoke(job);
        write.invoke(writer,job);
        writer=open.newInstance(file);job=saved.get(writer);
        check("speed_upgraded".equals(resolve.invoke(null,null,writer,job,UpgradePayment.APPLIED)),
                "matching debit restores exact active accounting after another checkpoint");
        var after=cast(order.invoke(job,"cancelled"));
        long afterSpent=oldSpent+Math.max(0,2-upgradesAt)*REPLACE+UNIT+NEW;
        check(after.spent()==afterSpent&&after.spentLabor()==originalPlaced*OLD+NEW
                &&after.refund()==base+extra-afterSpent,"spent fast labor once; refund all unfinished costs");
        var ledger=(RealtyOrderMaterials.Accumulator)mats.get(job);
        var snapshot=ledger==null?null:ledger.snapshot();
        check(legacy?snapshot==null:snapshot!=null&&snapshot.matches(after)
                &&snapshot.rows().get(0).spentCents()==(originalPlaced+1L)*UNIT,
                "material cost excludes the entire extra labor");
        var history=RealtyOrderHistory.open(dir.resolve("history"),OWNER);
        history.record(after,snapshot);
        history=RealtyOrderHistory.open(dir.resolve("history"),OWNER);
        check(after.equals(history.find(id))&&java.util.Objects.equals(snapshot,history.materials(id)),
                "terminal history retains exact acceleration and material figures");
    }

    private static RealtyBuild.Order cast(Object value) {return (RealtyBuild.Order)value;}
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static Class<?> nested(String name){
        try{return Class.forName(RealtyBuild.class.getName()+"$"+name);}
        catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static Field field(Class<?> owner,String name)throws Exception{var value=owner.getDeclaredField(name);value.setAccessible(true);return value;}
    private static Constructor<?> ctor(Class<?> owner,Class<?>... params)throws Exception{var value=owner.getDeclaredConstructor(params);value.setAccessible(true);return value;}
    private static Method method(Class<?> owner,String name,Class<?>... params)throws Exception{var value=owner.getDeclaredMethod(name,params);value.setAccessible(true);return value;}
}

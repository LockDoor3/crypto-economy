package com.sss.cryptoeconomy.realty;

import com.sss.cryptoexchange.economy.RealtyWallet;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class RealtyFeeCheckpointTest {
    private static final long FEE = RealtyWallet.ORDER_FEE_CENTS;
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null, true);
        BuiltInRegistries.bootStrap();
        checkQuotes();
        checkContainerStates();
        checkRedstonePlacement();
        var dir = Files.createTempDirectory("realty-first-placement-test-");
        try {
            var file = dir.resolve("queue.dat");
            var codec = new Checkpoint();
            var clear = codec.step.newInstance(new BlockPos(0,64,0), Blocks.DIRT.defaultBlockState(),
                    Blocks.AIR.defaultBlockState(), 10L, 10L);
            var solid = codec.step.newInstance(new BlockPos(1,64,0), Blocks.AIR.defaultBlockState(),
                    Blocks.STONE.defaultBlockState(),150L,0L);
            var plan = List.of(clear,solid);
            var owner = UUID.randomUUID();
            var legacy = codec.oldJob.newInstance(UUID.randomUUID(),owner,Level.OVERWORLD,false,160L,plan,"Legacy",3L,
                    100L,true,true,new RealtyPlacementRange(new BlockPos(0,64,0),16));
            codec.advance.invoke(legacy);
            codec.write(file,legacy);
            // Legacy v4 had only origin; absence of the extra radius tag is supported with its legacy hard default.
            var oldTag=NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.create(256L*1024*1024)); oldTag.remove("offerRadius");
            NbtIo.writeCompressed(oldTag,file);
            check(oldTag.getIntOr("version",0)==4,"legacy manifest fixture");
            var recovered=codec.read(file);
            var old=codec.order(recovered,"cancelled");
            check(old.placed()==1 && old.orderFee()==0 && old.orderFeeSpent()==0 && old.charged()==160
                    && old.spent()==10 && old.refund()==150 && codec.materials.get(recovered)==null,
                    "legacy v4 partial order keeps quote/refund and no retroactive fee/material details");
            check(((RealtyPlacementRange)codec.range.get(recovered)).radius()==200,"legacy radius not affected by current config");

            var modern = codec.job.newInstance(UUID.randomUUID(),owner,Level.OVERWORLD,false,160L,plan,"Current",4L,
                    100L,true,true,new RealtyPlacementRange(new BlockPos(0,64,0),16),FEE,true);
            var pending=codec.order(modern,"waiting");
            check(pending.placed()==0 && pending.orderFee()==FEE && pending.orderFeeSpent()==0
                    && pending.charged()==160 && pending.spent()==0 && pending.refund()==160,"held fee not counted as spending");
            codec.advance.invoke(modern);
            check(!(boolean)codec.prove.invoke(modern,0,Blocks.AIR.defaultBlockState()),"clearing cannot earn the fee");
            codec.write(file,modern);
            var reloadedAfterClear=codec.read(file);
            var cancelled=codec.order(reloadedAfterClear,"cancelled");
            check(cancelled.placed()==1 && cancelled.clearsDone()==1 && cancelled.charged()==160
                    && cancelled.orderFeeSpent()==0 && cancelled.spent()==10 && cancelled.refund()==150
                    && !(boolean)codec.durable.get(reloadedAfterClear),"v5 clear/cancel after restart without fee capture");
            check(((RealtyPlacementRange)codec.range.get(reloadedAfterClear)).radius()==16,"v5 range frozen");

            codec.advance.invoke(reloadedAfterClear);
            check(!(boolean)codec.prove.invoke(reloadedAfterClear,1,Blocks.DIRT.defaultBlockState()),
                    "result must match the intended non-air placement");
            check((boolean)codec.prove.invoke(reloadedAfterClear,1,Blocks.STONE.defaultBlockState()),
                    "exact verified solid earns fee");
            check(!(boolean)codec.prove.invoke(reloadedAfterClear,1,Blocks.STONE.defaultBlockState()),
                    "one proof per order");
            codec.write(file,reloadedAfterClear);
            var afterProof=codec.read(file);
            check((boolean)codec.durable.get(afterProof),"positive proof survives checkpoint");
            check(codec.order(afterProof,"in_progress").orderFeeSpent()==0,"saved proof is not mistaken for wallet debit");
            // Wallet idempotency/replay is exercised in RealtyWalletHistoryTest. Simulate only its proven capture bit here.
            codec.captured.set(afterProof,true);
            var completed=codec.order(afterProof,"completed");
            check(completed.charged()==160+FEE && completed.spent()==160+FEE && completed.refund()==0
                    && completed.orderFeeSpent()==FEE,"capture accounted once and kept separate from work");
            check(completed.plannedLabor()==100 && completed.spentLabor()==100 && completed.plannedReplacement()==10,
                    "fee doesn't leak into material/labor/replacement");
            checkFiveSpeedCheckpoints(codec, file);
        } finally {
            try (var files=Files.list(dir)) {
                for (var file : files.toList()) Files.deleteIfExists(file);
            }
            Files.deleteIfExists(dir);
        }
        System.out.println("Realty fee quotes, legacy v4, exact v5 clearance/cancellation and durable non-air proof passed.");
    }

    private static void checkContainerStates() {
        var east = net.minecraft.core.Direction.EAST;
        var facing = net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
        var slots = net.minecraft.world.level.block.ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES;
        var shelf = Blocks.CHISELED_BOOKSHELF.defaultBlockState().setValue(facing,east);
        var filled = shelf;
        for(var slot:slots) filled=filled.setValue(slot,true);
        check(LitematicReader.emptyContainerState(filled)==shelf,"empty shelves retain facing and show no books");

        var lectern = Blocks.LECTERN.defaultBlockState().setValue(facing,east);
        check(LitematicReader.emptyContainerState(lectern
                .setValue(net.minecraft.world.level.block.LecternBlock.HAS_BOOK,true)
                .setValue(net.minecraft.world.level.block.LecternBlock.POWERED,true))==lectern,
                "empty lectern keeps facing, no book or book power");
        var jukebox = Blocks.JUKEBOX.defaultBlockState();
        check(LitematicReader.emptyContainerState(jukebox
                .setValue(net.minecraft.world.level.block.JukeboxBlock.HAS_RECORD,true))==jukebox,"empty jukebox has no disc");
        var barrel = Blocks.BARREL.defaultBlockState();
        check(LitematicReader.emptyContainerState(barrel
                .setValue(net.minecraft.world.level.block.BarrelBlock.OPEN,true))==barrel,"a new barrel is closed");
        var wire = Blocks.REDSTONE_WIRE.defaultBlockState().setValue(net.minecraft.world.level.block.RedstoneWireBlock.POWER,15);
        check(LitematicReader.emptyContainerState(wire)==wire,"unrelated block states remain unchanged");
    }

    private static void checkFiveSpeedCheckpoints(Checkpoint codec, Path file) throws Exception {
        var type = codec.job.getDeclaringClass();
        var ctor = type.getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,
                List.class,String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,
                long.class,boolean.class,RealtySpeed.class);
        var mode = type.getDeclaredField("placementSpeed");
        var pace = type.getDeclaredField("pace");
        var pause = type.getDeclaredField("manualPause");
        var accelerate = type.getDeclaredMethod("canAccelerate");
        var upgradedPace = type.getDeclaredMethod("installUpgradedPace");
        var funded = type.getDeclaredField("funded");
        for (var member : List.of(ctor,mode,pace,pause,accelerate,upgradedPace,funded)) member.setAccessible(true);

        var pos = new BlockPos(0,64,0);
        for (var speed : RealtySpeed.values()) {
            long cost = speed.cents()+3;
            var step = codec.step.newInstance(pos,Blocks.AIR.defaultBlockState(),Blocks.STONE.defaultBlockState(),cost,0L);
            boolean initialFast = speed == RealtySpeed.FAST || speed == RealtySpeed.VERY_FAST || speed == RealtySpeed.INSTANT;
            var job = ctor.newInstance(UUID.randomUUID(),UUID.randomUUID(),Level.OVERWORLD,initialFast,cost,
                    List.of(step),"Five speed terms",5L,speed.cents(),false,true,
                    new RealtyPlacementRange(pos,16),FEE,true,speed);
            pause.set(job,true);
            codec.write(file,job);
            var tag = NbtIo.readCompressed(file, net.minecraft.nbt.NbtAccounter.create(256L*1024*1024));
            check(tag.getIntOr("version",0)==9 && tag.getStringOr("placementSpeed","").equals(speed.name()), "stored speed id");
            var loaded = codec.read(file);
            funded.set(loaded,true);
            check(mode.get(loaded)==speed && (boolean)pause.get(loaded), "restored speed and pause");
            check((boolean)accelerate.invoke(loaded)==(speed==RealtySpeed.NORMAL), "only ordinary can upgrade to fast");
            var active = codec.order(loaded,"paused_by_player");
            check(active.laborRate()==speed.cents() && active.charged()==cost && active.refund()==cost,
                    "restored original price and untouched refundable total");
            var restoredPace=(RealtyBuildPace)pace.get(loaded);
            int dispatched=0;
            for(int t=0;t<20;t++)dispatched+=restoredPace.dispatch(t);
            check(dispatched==(speed==RealtySpeed.INSTANT?20*RealtyBuildPace.MAX_BLOCKS_PER_DISPATCH:speed.blocksPerSecond()),
                    "restored selected scheduler");
            if(speed==RealtySpeed.NORMAL){
                upgradedPace.invoke(loaded);
                var upgraded=(RealtyBuildPace)pace.get(loaded);
                check(upgraded.dispatch(0)==1 && !upgraded.batched(), "retired acceleration receipts retain their original 20/s dispatch");
            }
        }
    }

    private static void checkRedstonePlacement() throws Exception {
        var wire = net.minecraft.world.level.block.RedstoneWireBlock.POWER;
        var east = net.minecraft.world.level.block.RedstoneWireBlock.EAST;
        var desired = Blocks.REDSTONE_WIRE.defaultBlockState().setValue(wire, 15)
                .setValue(east, net.minecraft.world.level.block.state.properties.RedstoneSide.UP);
        var recalculated = desired.setValue(wire, 0);
        check(RealtyBuild.placementMatches(desired, recalculated), "wire physically placed before its power source");
        check(RealtyBuild.frozenBeforeMatches(desired,recalculated,true),"full clear accepts the same wire after a neighbor changed power");
        check(!RealtyBuild.frozenBeforeMatches(desired,recalculated,false),"normal placement remains exact");
        check(!RealtyBuild.frozenBeforeMatches(desired,Blocks.AIR.defaultBlockState(),true),"a missing wire is never credited as removed");
        check(!RealtyBuild.frozenBeforeMatches(desired,recalculated.setValue(east,
                net.minecraft.world.level.block.state.properties.RedstoneSide.SIDE),true),"changed wiring is outside the confirmation");
        for(var waiting : List.of("waiting_terrain","waiting_space")) {
            var timing = new RealtyOrderTiming().read(UUID.randomUUID(),waiting,1,10,1,1_000,1_000);
            check(RealtyOrderTiming.isBuilding(waiting)&&timing.phase()==RealtyOrderTiming.Phase.PAUSED,
                    "site waits keep order controls active without a fictitious ETA");
        }
        check(RealtyBuild.placementMatches(recalculated, desired), "new wire may also gain power during placement");
        check(!RealtyBuild.placementMatches(desired, recalculated.setValue(east,
                net.minecraft.world.level.block.state.properties.RedstoneSide.SIDE)), "wire connections are still exact");
        check(!RealtyBuild.placementMatches(desired, Blocks.AIR.defaultBlockState()), "missing wire still fails");
        check(!RealtyBuild.placementMatches(desired, Blocks.REPEATER.defaultBlockState()), "different block still fails");
        var piston = Blocks.STICKY_PISTON.defaultBlockState();
        var extended=piston.setValue(net.minecraft.world.level.block.piston.PistonBaseBlock.EXTENDED, true);
        check(RealtyBuild.placementMatches(piston, extended), "piston extension can be computed by the world");
        check(!RealtyBuild.frozenBeforeMatches(piston,extended,true),"a previously retracted piston is not authorized to be removed extended");
        var repeater=Blocks.REPEATER.defaultBlockState();
        check(!RealtyBuild.placementMatches(repeater, repeater.setValue(
                net.minecraft.world.level.block.RepeaterBlock.DELAY, 4)), "configured repeater delay must still match");
        var lamp=Blocks.REDSTONE_LAMP.defaultBlockState();
        check(RealtyBuild.placementMatches(lamp, lamp.setValue(
                net.minecraft.world.level.block.RedstoneLampBlock.LIT, true)), "live lamp power is recalculated");

        var codec = new Checkpoint();
        var pos = new BlockPos(0, 64, 0);
        var step = codec.step.newInstance(pos, Blocks.AIR.defaultBlockState(), desired, 103L, 0L);
        var job = codec.job.newInstance(UUID.randomUUID(), UUID.randomUUID(), Level.OVERWORLD, false, 103L,
                List.of(step), "Recalculated wire", 3L, 100L, false, true, new RealtyPlacementRange(pos,16), FEE,true);
        check(!(boolean)codec.prove.invoke(job,0,recalculated), "no fee proof before advancing the write");
        codec.advance.invoke(job);
        check((boolean)codec.prove.invoke(job,0,recalculated), "recalculated wire can be the first verified block");
        check(!(boolean)codec.prove.invoke(job,0,recalculated), "the first wire cannot cause duplicate fee proof");
        var receipt = codec.order(job,"completed");
        check(receipt.placed()==1 && receipt.spent()==103 && receipt.refund()==0,
                "same frozen labor and material accounting for recalculated wire");
    }

    private static void checkQuotes() {
        var one=RealtyQuote.withOrderFee(new RealtyQuote.Quote(39,100,1,List.of()));
        check(one.orderFee()==FEE && one.baseTotal()==139 && one.total()==FEE+139,"even a single solid previews the fee");
        check(RealtyQuote.withOrderFee(one).equals(one),"fee not added twice");
        var clear=RealtyQuote.fullQuote(new RealtyQuote.Quote(0,0,0,List.of()),1,1,List.of());
        check(RealtyQuote.withOrderFee(clear).orderFee()==0,"air-only work has no fee or hold");
        check(RealtyQuote.withOrderFee(new RealtyQuote.Quote(0,0,0,List.of())).total()==0,"opening/no work has no fee");
        var unpriced=new RealtyQuote.Quote(0,100,1,List.of("missing"));
        check(RealtyQuote.withOrderFee(unpriced).orderFee()==0,"unavailable orders have no fee");
        var overflow=RealtyQuote.withOrderFee(new RealtyQuote.Quote(Long.MAX_VALUE-1,1,1,List.of()));
        check(overflow.orderFee()==0 && !overflow.unavailable().isEmpty(),"combined quote overflow fails closed");
    }

    private static final class Checkpoint {
        final Constructor<?> job, oldJob, step, store;
        final Method advance, order, prove, write;
        final Field saved, materials, durable, captured, range;
        Checkpoint() throws Exception {
            String prefix=RealtyBuild.class.getName()+"$";
            var j=Class.forName(prefix+"Job");
            var s=Class.forName(prefix+"Step");
            var q=Class.forName(prefix+"Store");
            job=j.getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,
                    String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class,long.class,boolean.class);
            oldJob=j.getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,List.class,
                    String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class);
            step=s.getDeclaredConstructor(BlockPos.class,BlockState.class,BlockState.class,long.class,long.class);
            store=q.getDeclaredConstructor(Path.class);
            advance=j.getDeclaredMethod("advance");
            order=j.getDeclaredMethod("order",String.class);
            prove=j.getDeclaredMethod("proveFirstPlacement",int.class,BlockState.class);
            write=q.getDeclaredMethod("write",j);
            saved=q.getDeclaredField("job");
            materials=j.getDeclaredField("materials");
            durable=j.getDeclaredField("feeProofDurable");
            captured=j.getDeclaredField("feeCaptured");
            range=j.getDeclaredField("range");
            for(var member : List.of(job,oldJob,step,store,advance,order,prove,write,saved,materials,durable,captured,range))
                member.setAccessible(true);
        }
        void write(Path file,Object plan) throws Exception { write.invoke(store.newInstance(file),plan); }
        Object read(Path file) throws Exception {
            Object value=saved.get(store.newInstance(file));
            check(value!=null,"checkpoint reload");
            return value;
        }
        RealtyBuild.Order order(Object plan,String status) throws Exception {
            return (RealtyBuild.Order)order.invoke(plan,status);
        }
    }

    private static void check(boolean pass,String what){if(!pass)throw new AssertionError(what);}
}

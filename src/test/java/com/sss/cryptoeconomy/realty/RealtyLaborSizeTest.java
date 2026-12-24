package com.sss.cryptoeconomy.realty;

import java.io.RandomAccessFile;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

public final class RealtyLaborSizeTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null, true);
        BuiltInRegistries.bootStrap();
        checkRatesAndPreview();
        var dir = Files.createTempDirectory("realty-checkpoint-test-");
        try {
            checkImport(dir.resolve("import.litematic"));
            checkMaximumCheckpoint(dir);
        } finally {
            // Isolated fixture directory. No real player data or saves.
            try (var files = Files.list(dir)) {
                for (var path : files.toList()) Files.deleteIfExists(path);
            }
            Files.deleteIfExists(dir);
        }
        System.out.println("Realty tariff boundaries, exact quote/refund, import diagnostics and 300k checkpoint passed.");
    }

    private static void rate(int size, long normal, long fast) {
        var tier = RealtyLabor.forOriginalBlocks(size);
        check(tier.centsPerBlock(false) == normal && tier.centsPerBlock(true) == fast, "tariff at " + size);
    }

    private static void checkRatesAndPreview() {
        rate(0, 100, 500);
        rate(806, 100, 500);
        rate(99_999, 100, 500);
        rate(100_000, 150, 750);
        rate(300_000, 150, 750);
        rate(999_999, 150, 750);
        rate(1_000_000, 900, 5_000);
        rate(2_500_000, 900, 5_000);
        check(RealtyLabor.speedForFrozenRate(900, false)==250 && RealtyLabor.speedForFrozenRate(5_000, true)==750,
                "large tier speed comes from the same frozen tariff used for billing");
        for (long old : new long[]{-1, 50, 100, 150, 500, 750}) {
            check(RealtyLabor.speedForFrozenRate(old,false)==2 && RealtyLabor.speedForFrozenRate(old,true)==50,
                    "legacy order retains its old pace and never compares its remaining size");
        }
        check(!RealtyBuild.exceedsOperationLimit(5_000_000) && RealtyBuild.exceedsOperationLimit(5_000_001),
                "operation limit is inclusive and separate from imported slots");
        check(RealtyBuild.MAX_SCAN_CELLS >= RealtyBuild.MAX_BLOCKS, "scan can cover the full operation budget");
        check(RealtyBuild.previewRefreshTicks(806, false, false) == 30
                && RealtyBuild.previewRefreshTicks(806, true, true) == 20
                && RealtyBuild.previewRefreshTicks(300_000, true, false) > 100
                && RealtyBuild.previewRefreshTicks(1_000_000, true, true) <= 80,
                "heavy previews debounce; keep the existing cadence for small ones");
    }

    private static void checkImport(Path file) throws Exception {
        try {
            NbtIo.writeCompressed(schematic(99_999), file);
            var below = LitematicReader.read(file);
            check(below.cells().size()==99_999 && below.airPositions().size()==2001
                    && RealtyLabor.forOriginalBlocks(below.cells().size()).normal()==100,
                    "air and misleading metadata cannot raise the tariff");
            NbtIo.writeCompressed(schematic(100_000), file);
            var original = LitematicReader.read(file);
            check(original.cells().size()==100_000 && original.airPositions().size()==2000,
                    "production importer selects tariff from actual block grid");
            var bound = RealtyLabor.forOriginalBlocks(original.cells().size());
            // Only 2 cells remain after matches and hidden materials. Preview and charge still use the original tier.
            var remaining = original.cells().subList(0, 2);
            for (boolean fast : new boolean[]{false,true}) {
                long rate = bound.centsPerBlock(fast);
                var preview = RealtyQuote.calculateQuote(remaining, rate,
                        (item, count) -> item == Items.STONE ? BigInteger.valueOf(3L * count) : null);
                var charged = RealtyQuote.calculateDetailed(remaining, rate,
                        (item, count) -> item == Items.STONE ? BigInteger.valueOf(3L * count) : null);
                var full = RealtyQuote.fullQuote(charged.quote(), 2, 3, List.of());
                check(preview.equals(charged.quote()) && full.labor()==2*rate && full.materials()==6
                        && full.replacement()==30 && full.blocks()==4, "unchanged material, clearing and exact quote");
                long[] stepCosts = {10,10,charged.cellCents().get(remaining.get(0).pos())+10,
                        charged.cellCents().get(remaining.get(1).pos())};
                check(RealtyBuild.consumedCents(stepCosts,4) == full.total()
                        && full.total()-RealtyBuild.consumedCents(stepCosts,3)==rate+3,
                        "refund only unused material and original tariff; clear fees remain independent");
            }

            var badVolume=schematic(1);
            badVolume.getCompoundOrEmpty("Regions").getCompoundOrEmpty("test").put("Size", point(251,200,200));
            NbtIo.writeCompressed(badVolume,file);
            limited(file, LitematicReader.Limit.CELLS);
            var axis=schematic(1);
            axis.getCompoundOrEmpty("Regions").getCompoundOrEmpty("test").put("Position",point(2049,0,0));
            NbtIo.writeCompressed(axis,file);
            limited(file, LitematicReader.Limit.AXIS);
            var manyRegions=schematic(1);
            for(int i=0;i<256;i++) manyRegions.getCompoundOrEmpty("Regions").put("extra"+i,new CompoundTag());
            NbtIo.writeCompressed(manyRegions,file);
            limited(file,LitematicReader.Limit.REGIONS);
            var palette=schematic(1);
            var oversized=new ListTag();
            var state=new CompoundTag(); state.putString("Name","minecraft:stone");
            for(int i=0;i<=65_536;i++) oversized.add(state);
            palette.getCompoundOrEmpty("Regions").getCompoundOrEmpty("test").put("BlockStatePalette",oversized);
            NbtIo.writeCompressed(palette,file);
            limited(file,LitematicReader.Limit.PALETTE);
            var largeNBT=schematic(1);
            largeNBT.putByteArray("SupplementalData",new byte[Math.toIntExact(RealtyLimits.DEFAULT.decodedBytes()+1)]);
            NbtIo.writeCompressed(largeNBT,file);
            limited(file,LitematicReader.Limit.NBT);
            try(var sparse=new RandomAccessFile(file.toFile(),"rw")) {
                sparse.setLength(RealtyLimits.DEFAULT.compressedBytes()+1);
            }
            limited(file,LitematicReader.Limit.COMPRESSED);
        } finally { Files.deleteIfExists(file); }
    }

    private static void limited(Path file,LitematicReader.Limit expected) throws Exception {
        try { LitematicReader.read(file); }
        catch (java.io.IOException error) {
            var limit = LitematicReader.sizeLimit(new java.util.concurrent.CompletionException(error));
            check(limit == expected,"expected distinct import size limit " + expected + ", got " + limit + ": " + error);
            return;
        }
        throw new AssertionError("oversized fixture imported: "+expected);
    }

    private static CompoundTag schematic(int occupied) {
        var root=new CompoundTag();
        root.putInt("Version",6);
        root.putInt("MinecraftDataVersion",SharedConstants.WORLD_VERSION);
        var metadata=new CompoundTag();
        metadata.putString("Name","Labor test");
        metadata.putInt("TotalBlocks",7);
        root.put("Metadata",metadata);
        var regions=new CompoundTag(); root.put("Regions",regions);
        var region=new CompoundTag(); regions.put("test",region);
        region.put("Position",point(0,0,0)); region.put("Size",point(100,10,102));
        var palette=new ListTag();
        for(String id:List.of("minecraft:air","minecraft:stone")){
            var state=new CompoundTag();state.putString("Name",id);palette.add(state);
        }
        region.put("BlockStatePalette",palette);
        long[] words=new long[(102_000*2+63)/64];
        Arrays.fill(words,0,occupied/32,0x5555555555555555L);
        for(int i=0;i<occupied%32;i++) words[occupied/32] |= 1L << (2*i);
        region.putLongArray("BlockStates",words);
        return root;
    }

    private static CompoundTag point(int x,int y,int z){
        var tag=new CompoundTag();
        tag.putInt("x",x);tag.putInt("y",y);tag.putInt("z",z);
        return tag;
    }

    private static void checkMaximumCheckpoint(Path dir) throws Exception {
        // Round-trip the production manifest codec at the previously supported 300k limit. No world, client or wallet is started.
        var storeClass=Class.forName(RealtyBuild.class.getName()+"$Store");
        var jobClass=Class.forName(RealtyBuild.class.getName()+"$Job");
        var stepClass=Class.forName(RealtyBuild.class.getName()+"$Step");
        var storeCtor=storeClass.getDeclaredConstructor(Path.class);storeCtor.setAccessible(true);
        var stepCtor=stepClass.getDeclaredConstructor(BlockPos.class,BlockState.class,BlockState.class,long.class,long.class);
        stepCtor.setAccessible(true);
        var jobCtor=jobClass.getDeclaredConstructor(UUID.class,UUID.class,ResourceKey.class,boolean.class,long.class,
                List.class,String.class,long.class,long.class,boolean.class,boolean.class,RealtyPlacementRange.class);
        jobCtor.setAccessible(true);
        var advance=jobClass.getDeclaredMethod("advance");advance.setAccessible(true);
        var order=jobClass.getDeclaredMethod("order",String.class);order.setAccessible(true);
        var write=storeClass.getDeclaredMethod("write",jobClass);write.setAccessible(true);
        var saved=storeClass.getDeclaredField("job");saved.setAccessible(true);
        final int legacyMax=300_000;
        var plan=new ArrayList<>(legacyMax);
        var workBlocks=legacyMax-10;
        long rate=RealtyLabor.forOriginalBlocks(workBlocks).fast(); 
        long total=100+workBlocks*(rate+13);
        var id=UUID.randomUUID();var owner=UUID.randomUUID();
        for(int i=0;i<legacyMax;i++){
            boolean clear=i<10;
            var at=new BlockPos(i%100,64+(i/10_000),i/100%100);
            plan.add(stepCtor.newInstance(at,Blocks.DIRT.defaultBlockState(),
                    clear?Blocks.AIR.defaultBlockState():Blocks.STONE.defaultBlockState(),clear?10:rate+13,10L));
        }
        var job=jobCtor.newInstance(id,owner,Level.OVERWORLD,true,total,plan,"Rate test",10L,rate,true,true,
                new RealtyPlacementRange(new BlockPos(0,64,0),150));
        for(int i=0;i<12;i++)advance.invoke(job);
        var file=dir.resolve("order.dat");
        write.invoke(storeCtor.newInstance(file), job);
        long compressedSize = Files.size(file);
        check(compressedSize<8192*1024,"representative 300k-order checkpoint fits the 24 MiB shared bound");
        var read=storeCtor.newInstance(file);
        check(saved.get(read)!=null,"maximum checkpoint reload");
        var loadedRange=jobClass.getDeclaredField("range"); loadedRange.setAccessible(true);
        var savedRange=(RealtyPlacementRange)loadedRange.get(saved.get(read));
        check(savedRange.radius()==150 && savedRange.contains(savedRange.center().east(150))
                && !savedRange.contains(savedRange.center().east(151)), "accepted radius frozen across reload");
        var actual=(RealtyBuild.Order)order.invoke(saved.get(read),"cancelled");
        check(actual.blocks()==300_000 && actual.placed()==12 && actual.clearsDone()==10
                && actual.laborRate()==rate && actual.plannedLabor()==workBlocks*rate && actual.spentLabor()==2*rate
                && actual.spent()==100+2*(rate+13) && actual.refund()==total-actual.spent(),"frozen max plan remains exact");
        var history=RealtyOrderHistory.open(dir,owner);
        history.record(actual);
        check(actual.equals(RealtyOrderHistory.open(dir,owner).find(id)),"300k cancellation record survives reload");
        System.out.println("Round-tripped compressed 300k-operation manifest: " + compressedSize + " bytes.");
        try(var sparse=new RandomAccessFile(file.toFile(),"rw")) {
            sparse.setLength(RealtyBuild.MAX_CHECKPOINT_BYTES+1);
        }
        try {
            RealtyBuild.ensureCheckpointSize(file);
            throw new AssertionError("checkpoint cap must also apply before the durable write or debit");
        } catch (RealtyBuild.CheckpointTooLarge expected) { }
    }

    private static void check(boolean pass,String what){if(!pass)throw new AssertionError(what);}
}

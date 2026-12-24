package com.sss.cryptoeconomy.realty;

import java.lang.management.ManagementFactory;
import java.lang.management.MemoryType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;

public final class RealtyLargeImportTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null, true);
        BuiltInRegistries.bootStrap();
        var fixture = Files.createTempFile("eco-large-reader-", ".litematic");
        try {
            dense(fixture);
            sparse(fixture);
            overlaps(fixture);
            upperLimits(fixture);
        } finally { Files.deleteIfExists(fixture); }
        check(RealtyLimits.DEFAULT.schemeCells() == 5_000_000, "default import cap, independent of order limits");
        if (args.length == 2) {
            rejects(Path.of(args[0]), LitematicReader.Limit.CELLS); // 8,836,800 cells incl. air
            rejects(Path.of(args[1]), LitematicReader.Limit.NBT);
        }
        check(RealtyLimits.DEFAULT.decodedBytes() == 256L * 1024 * 1024, "default NBT cap remains separate");
        System.out.printf("Large schematic checks passed. JVM max heap %d MiB; summed memory-pool peaks %.1f MiB (not concurrent).%n",
                Runtime.getRuntime().maxMemory() / (1024 * 1024), peakHeapMib());
    }

    private static void dense(Path path) throws Exception {
        var nbt = root();
        nbt.getCompoundOrEmpty("Regions").put("dense", region(0, 0, 0, 250, 100, 200, true, false));
        NbtIo.writeCompressed(nbt, path);
        long start = System.nanoTime();
        var actual = LitematicReader.read(path);
        check(actual.cells().size() == 5_000_000 && actual.airPositions().isEmpty(), "5m dense at inclusive max");
        check(actual.cells().get(0).pos().equals(BlockPos.ZERO)
                && actual.cells().get(4_999_999).pos().equals(new BlockPos(249,99,199)), "packed corner order");
        check(RealtyQuote.catalogMaterials(actual).items().get(Items.STONE) == 5_000_000, "dense materials counted exactly");
        timed("5m solid", start);
    }

    private static void sparse(Path path) throws Exception {
        var nbt = root();
        nbt.getCompoundOrEmpty("Regions").put("sparse", region(0, 0, 0, 250, 100, 200, false, true));
        NbtIo.writeCompressed(nbt, path);
        long start = System.nanoTime();
        var actual = LitematicReader.read(path);
        check(actual.cells().size() == 2 && actual.airPositions().size() == 4_999_998, "5m sparse with explicit air");
        check(actual.cells().get(0).pos().equals(BlockPos.ZERO)
                && actual.cells().get(1).pos().equals(new BlockPos(249,99,199))
                && actual.airPositions().get(0).equals(new BlockPos(1,0,0))
                && actual.airPositions().get(4_999_997).equals(new BlockPos(248,99,199)), "exact packed air positions");
        timed("5m sparse full read", start);
        start = System.nanoTime();
        var catalog = LitematicReader.readForCatalog(path);
        check(catalog.cells().equals(actual.cells()) && catalog.airPositions().isEmpty(), "catalog remains lightweight");
        timed("5m sparse catalogue read", start);
        var summaryType = Class.forName(RealtyCatalogScreen.class.getName() + "$Summary");
        var read = summaryType.getDeclaredMethod("read", Path.class, summaryType);
        read.setAccessible(true);
        var summary = read.invoke(null, path, null);
        var materials = summaryType.getDeclaredMethod("materials");
        materials.setAccessible(true);
        var bill = (RealtyQuote.MaterialBill) materials.invoke(summary);
        check(bill != null && bill.items().get(Items.STONE) == 2, "catalogue thumbnail and estimate at 5m");

    }

    private static void overlaps(Path path) throws Exception {
        var nbt = root();
        var regions = nbt.getCompoundOrEmpty("Regions");
        regions.put("a", region(0,0,0,250,50,200,true,false));
        regions.put("b", region(1,0,0,250,50,200,true,false));
        NbtIo.writeCompressed(nbt, path);
        long start = System.nanoTime();
        var merged = LitematicReader.read(path);
        check(merged.cells().size()==2_510_000 && merged.airPositions().isEmpty(), "large equal overlaps deduplicate");
        check(merged.cells().get(249).pos().equals(new BlockPos(249,0,0))
                && merged.cells().get(250).pos().equals(new BlockPos(250,0,0))
                && merged.cells().get(251).pos().equals(new BlockPos(0,0,1)), "multiregion merge ordering");
        timed("5m multiregion (2.51m unique)", start);
    }

    private static void upperLimits(Path path) throws Exception {
        var nbt = root();
        var regions = nbt.getCompoundOrEmpty("Regions");
        regions.put("a", region(0,0,0,250,100,200,false,true));
        regions.put("b", region(0,0,0,1,1,1,true,false));
        NbtIo.writeCompressed(nbt, path);
        rejects(path, LitematicReader.Limit.CELLS); // 5,000,001 region slots even if positions overlap
        nbt = root();
        nbt.getCompoundOrEmpty("Regions").put("wide", region(0,0,0,251,100,200,false,true));
        NbtIo.writeCompressed(nbt, path);
        rejects(path, LitematicReader.Limit.CELLS);
        nbt = root();
        nbt.putInt("Version", 8);
        nbt.getCompoundOrEmpty("Regions").put("new", region(0,0,0,1,1,1,true,false));
        NbtIo.writeCompressed(nbt, path);
        try {
            LitematicReader.read(path);
            throw new AssertionError("format 8 must not be accepted");
        } catch (java.io.IOException rejected) {
            check(rejected.getMessage().contains("version: 8"), "readable size doesn't waive the format gate");
        }
    }

    private static CompoundTag root() {
        var tag = new CompoundTag();
        tag.putInt("Version", 6);
        tag.putInt("MinecraftDataVersion", SharedConstants.WORLD_VERSION);
        tag.put("Regions", new CompoundTag());
        return tag;
    }

    private static CompoundTag region(int x, int y, int z, int w, int h, int d, boolean dense, boolean sparse) {
        var tag = new CompoundTag();
        var palette = new ListTag();
        for (String id : List.of("minecraft:air", "minecraft:stone")) {
            var state = new CompoundTag();
            state.putString("Name", id);
            palette.add(state);
        }
        tag.put("Position", point(x, y, z));
        tag.put("Size", point(w, h, d));
        tag.put("BlockStatePalette", palette);
        int slots = w * h * d;
        var packed = new long[(slots + 31) / 32];
        if (dense) Arrays.fill(packed, 0x5555555555555555L);
        if (sparse) {
            packed[0] = 1;
            packed[packed.length - 1] |= 1L << (((slots - 1) & 31) * 2);
        }
        tag.putLongArray("BlockStates", packed);
        return tag;
    }

    private static CompoundTag point(int x,int y,int z) {
        var tag=new CompoundTag();
        tag.putInt("x",x); tag.putInt("y",y); tag.putInt("z",z);
        return tag;
    }

    private static void rejects(Path file, LitematicReader.Limit kind) throws Exception {
        try {
            LitematicReader.read(file);
            throw new AssertionError("accepted oversize: "+kind);
        } catch (java.io.IOException rejected) {
            check(LitematicReader.sizeLimit(rejected) == kind, "full read expected "+kind+": "+rejected);
        }
        try {
            LitematicReader.readForCatalog(file);
            throw new AssertionError("catalogue accepted oversize: "+kind);
        } catch (java.io.IOException rejected) {
            check(LitematicReader.sizeLimit(rejected) == kind, "expected "+kind+": "+rejected);
        }
    }

    private static void timed(String name,long start) {
        System.out.printf("Imported %s in %.3f s.%n",name,(System.nanoTime()-start)/1e9);
    }

    private static double peakHeapMib() {
        return ManagementFactory.getMemoryPoolMXBeans().stream()
                .filter(p -> p.getType() == MemoryType.HEAP)
                .mapToLong(p -> p.getPeakUsage().getUsed()).sum() / (1024d * 1024d);
    }

    private static void check(boolean passed, String detail) {
        if (!passed) throw new AssertionError(detail);
    }
}

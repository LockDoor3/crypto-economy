package com.sss.cryptoeconomy.realty;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.Bootstrap;

public final class RealtyImportAnchorTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null, true);
        BuiltInRegistries.bootStrap();

        var nbt = new CompoundTag();
        nbt.putInt("DataVersion", SharedConstants.WORLD_VERSION);
        nbt.put("size", vec(3, 1, 1));
        nbt.put("palette", colors());
        var blocks = new ListTag();
        for (int i = 0; i < 3; i++) {
            var entry = new CompoundTag();
            entry.put("pos", vec(i, 0, 0));
            entry.putInt("state", i);
            blocks.add(entry);
        }
        nbt.put("blocks", blocks);
        checkSimple(".nbt", nbt, List.of(new BlockPos(-1, 0, 0)), List.of(BlockPos.ZERO));

        var sponge = new CompoundTag();
        sponge.putInt("Version", 2);
        sponge.putInt("DataVersion", SharedConstants.WORLD_VERSION);
        dims(sponge, 3, 1, 1);
        sponge.putIntArray("Offset", new int[]{Integer.MIN_VALUE, -999, Integer.MAX_VALUE});
        var palette = new CompoundTag();
        palette.putInt("minecraft:stone", 0);
        palette.putInt("minecraft:air", 1);
        palette.putInt("minecraft:structure_void", 2);
        sponge.putInt("PaletteMax", 3);
        sponge.put("Palette", palette);
        sponge.putByteArray("BlockData", new byte[]{0, 1, 2});
        checkSimple(".schem", sponge, List.of(new BlockPos(-1, 0, 0)), List.of(BlockPos.ZERO));

        var classic = new CompoundTag();
        dims(classic, 4, 1, 1);
        classic.putString("Materials", "Alpha");
        classic.putInt("WEOffsetX", 50_000);
        classic.putInt("WEOffsetY", -999);
        classic.putInt("WEOffsetZ", Integer.MIN_VALUE);
        classic.putByteArray("Blocks", new byte[]{1, 0, 0, 1});
        classic.putByteArray("Data", new byte[]{0, 0, 0, 0});
        checkSimple(".schematic", classic, List.of(new BlockPos(-1, 0, 0), new BlockPos(2, 0, 0)),
                List.of(BlockPos.ZERO, new BlockPos(1, 0, 0)));

        var litematic = new CompoundTag();
        litematic.putInt("Version", 6);
        var regions = new CompoundTag();
        litematic.put("Regions", regions);
        regions.put("a", region(Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, -3, 36L));
        regions.put("b", region(Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE + 6, 1, 0L));
        checkSimple(".litematic", litematic, List.of(new BlockPos(-1, 0, -3), new BlockPos(1, 0, 3)),
                List.of(new BlockPos(0, 0, -3)));
        regions.getCompoundOrEmpty("b").put("Position", coordinates(Integer.MIN_VALUE, Integer.MIN_VALUE, 0));
        Path oversized = Files.createTempFile("eco-anchor-", ".litematic");
        try {
            NbtIo.writeCompressed(litematic, oversized);
            try {
                SchemeImports.readAnchored(oversized, RealtyLimits.HARD, true);
                throw new AssertionError("Reanchoring cannot collapse distant regions");
            } catch (LitematicReader.TooLarge rejected) {
                check(rejected.limit.kind() == LitematicReader.Limit.AXIS, "relative separation still bounded");
            }
        } finally { Files.deleteIfExists(oversized); }

        for (String file : args) {
            var path = Path.of(file);
            var construct = SchemeImports.readAnchored(path, RealtyLimits.HARD, true);
            var catalog = SchemeImports.readAnchored(path, RealtyLimits.HARD, false);
            check(catalog.cells().equals(construct.cells()), "fixture preview and construction agree");
            System.out.printf("%s: %d solids, %d explicit air%n", path.getFileName(), construct.cells().size(),
                    construct.airPositions().size());
        }
        System.out.println("Anchored import passed all 4 formats, extreme offsets, signed regions and explicit-air parity.");
    }

    private static void checkSimple(String suffix, CompoundTag root, List<BlockPos> solids, List<BlockPos> air) throws Exception {
        Path file = Files.createTempFile("eco-anchor-", suffix);
        try {
            NbtIo.writeCompressed(root, file);
            var construct = SchemeImports.readAnchored(file, RealtyLimits.HARD, true);
            var catalog = SchemeImports.readAnchored(file, RealtyLimits.HARD, false);
            check(construct.cells().stream().map(LitematicReader.Cell::pos).toList().equals(solids), suffix + " anchor");
            check(construct.airPositions().equals(air), suffix + " explicit air");
            check(catalog.cells().equals(construct.cells()) && catalog.airPositions().isEmpty(), suffix + " catalogue parity");
        } finally { Files.deleteIfExists(file); }
    }

    private static CompoundTag region(int x, int y, int z, int span, long words) {
        var tag = new CompoundTag();
        tag.put("Position", coordinates(x, y, z));
        tag.put("Size", coordinates(span, 1, 1));
        tag.put("BlockStatePalette", colors());
        tag.putLongArray("BlockStates", new long[]{words});
        return tag;
    }

    private static CompoundTag coordinates(int x, int y, int z) {
        var tag = new CompoundTag();
        tag.putInt("x", x); tag.putInt("y", y); tag.putInt("z", z);
        return tag;
    }

    private static ListTag vec(int x, int y, int z) {
        var list = new ListTag();
        list.add(IntTag.valueOf(x)); list.add(IntTag.valueOf(y)); list.add(IntTag.valueOf(z));
        return list;
    }

    private static ListTag colors() {
        var colors = new ListTag();
        for (String name : List.of("minecraft:stone", "minecraft:air", "minecraft:structure_void")) {
            var tag = new CompoundTag(); tag.putString("Name", name); colors.add(tag);
        }
        return colors;
    }

    private static void dims(CompoundTag root, int w, int h, int d) {
        root.putShort("Width", (short)w);
        root.putShort("Height", (short)h);
        root.putShort("Length", (short)d);
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
}


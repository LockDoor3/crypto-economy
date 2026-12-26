package com.sss.cryptoeconomy.realty;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class SchemeImportsTest {
    public static void main(String[] args) throws Exception {
        SharedConstants.tryDetectVersion();
        var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null, true);
        BuiltInRegistries.bootStrap();
        var nbt = Files.createTempFile("eco-structure-", ".NBT");
        var sponge = Files.createTempFile("eco-sponge-", ".schem");
        var classic = Files.createTempFile("eco-classic-", ".schematic");
        try {
            checksVanilla(nbt);
            checksSparseVanilla(nbt);
            checksSponge(sponge);
            checksClassic(classic);
            checksClassicPottedPlants(classic);
            if (args.length == 1) readingsForUserFiles(Path.of(args[0]));
        } finally {
            Files.deleteIfExists(nbt);
            Files.deleteIfExists(sponge);
            Files.deleteIfExists(classic);
        }
        System.out.println("Structure, Sponge v2/v3 and classic MCEdit import checks passed.");
    }

    private static void checksVanilla(Path path) throws Exception {
        var tag = new CompoundTag();
        tag.putInt("DataVersion", 3578);
        tag.put("size", vec(4, 1, 1));
        var palette = new ListTag();
        palette.add(state("minecraft:stone"));
        palette.add(state("minecraft:air"));
        palette.add(state("minecraft:structure_void"));
        tag.put("palette", palette);
        var blocks = new ListTag();
        blocks.add(entry(0, 0));
        blocks.add(entry(1, 1));
        blocks.add(entry(2, 2)); // X=3 is not specified at all.
        tag.put("blocks", blocks);
        NbtIo.writeCompressed(tag, path.toFile());
        var decoded = SchemeImports.read(path, RealtyLimits.HARD);
        check(decoded.cells().size() == 1 && decoded.airPositions().equals(java.util.List.of(new BlockPos(1,0,0))),
                "vanilla sparse cells and structure void are not clearing air");
        check(SchemeImports.readForCatalog(path, RealtyLimits.HARD).airPositions().isEmpty(), "catalog stores no air");
        try (var stream = new DataOutputStream(Files.newOutputStream(path))) { NbtIo.write(tag, stream); }
        check(SchemeImports.read(path, RealtyLimits.HARD).cells().equals(decoded.cells()), "raw and gzip .nbt agree");
        tag.putInt("DataVersion", 3579);
        NbtIo.writeCompressed(tag, path.toFile());
        invalid(path, "newer Minecraft data");
        tag.putInt("DataVersion", 3578);
        palette.set(0, state("eco:test_missing_block"));
        NbtIo.writeCompressed(tag, path.toFile());
        invalid(path, "Schematic has no placeable blocks");
        palette.set(0, state("minecraft:stone"));
        blocks.add(entry(0, 0));
        NbtIo.writeCompressed(tag, path.toFile());
        invalid(path, "Duplicate structure block");
        blocks.remove(3);
        tag.put("size", vec(251,100,200));
        NbtIo.writeCompressed(tag, path.toFile());
        tooBig(path, LitematicReader.Limit.CELLS);
    }

    private static void checksSparseVanilla(Path path) throws Exception {
        var tag = new CompoundTag();
        tag.putInt("DataVersion", 3578); tag.put("size", vec(128, 16, 128));
        var palette = new ListTag(); palette.add(state("minecraft:stone")); palette.add(state("minecraft:air"));
        tag.put("palette", palette);
        var blocks = new ListTag();
        var last=entry(0,0); last.put("pos",vec(127,15,127)); blocks.add(last);
        var empty=entry(0,1); empty.put("pos",vec(3,8,17)); blocks.add(empty);
        blocks.add(entry(9,0));
        tag.put("blocks",blocks); NbtIo.writeCompressed(tag,path.toFile());
        var decoded = SchemeImports.read(path, RealtyLimits.DEFAULT);
        check(decoded.cells().size()==2 && decoded.cells().get(0).pos().equals(new BlockPos(9,0,0))
                && decoded.cells().get(1).pos().equals(new BlockPos(127,15,127))
                && decoded.airPositions().equals(java.util.List.of(new BlockPos(3,8,17))),
                "sparse unordered entries preserve Y/Z/X placement order and only explicit air");
    }

    private static void checksSponge(Path path) throws Exception {
        var tag = new CompoundTag();
        tag.putInt("Version", 2);
        tag.putInt("DataVersion", 3578);
        dims(tag, 3, 1, 1);
        tag.putIntArray("Offset", new int[]{-2, 1, 3});
        var palette = new CompoundTag();
        palette.putInt("minecraft:oak_log[axis=x]", 0);
        palette.putInt("minecraft:air", 1);
        palette.putInt("minecraft:structure_void", 2);
        tag.putInt("PaletteMax", 3);
        tag.put("Palette", palette);
        tag.putByteArray("BlockData", new byte[]{0, 1, 2});
        NbtIo.writeCompressed(tag, path.toFile());
        var decoded = SchemeImports.read(path, RealtyLimits.HARD);
        check(decoded.cells().size() == 1 && decoded.airPositions().equals(java.util.List.of(new BlockPos(-1,1,3))),
                "Sponge offset and structure void");
        check(decoded.cells().get(0).state().toString().contains("axis=x"), "precise block state");

        tag.putInt("Version", 3);
        tag.remove("PaletteMax");
        tag.remove("Palette");
        tag.remove("BlockData");
        var block = new CompoundTag();
        block.put("Palette", palette);
        block.putByteArray("Data", new byte[]{0,1,2});
        tag.put("Blocks", block);
        var wrapper = new CompoundTag();
        wrapper.put("Schematic", tag);
        NbtIo.writeCompressed(wrapper, path.toFile());
        check(SchemeImports.read(path, RealtyLimits.HARD).cells().equals(decoded.cells()), "Sponge v2/v3 cells");
        block.putByteArray("Data", new byte[]{0,1,2,2});
        NbtIo.writeCompressed(wrapper, path.toFile());
        invalid(path, "Unexpected Sponge block grid");
        block.putByteArray("Data", new byte[]{0,1,(byte)128});
        NbtIo.writeCompressed(wrapper, path.toFile());
        invalid(path, "Truncated Sponge block grid");
        block.putByteArray("Data", new byte[]{0,1,2});
        palette.remove("minecraft:oak_log[axis=x]");
        palette.putInt("minecraft:oak_log[axis=diagonal]", 0);
        NbtIo.writeCompressed(wrapper, path.toFile());
        invalid(path, "Unsupported block state");
    }

    private static void checksClassic(Path path) throws Exception {
        var tag = new CompoundTag();
        tag.putString("Materials", "Alpha");
        dims(tag, 3, 1, 1);
        tag.putByteArray("Blocks", new byte[]{1,0,98});
        tag.putByteArray("Data", new byte[]{1,0,2});
        NbtIo.writeCompressed(tag, path.toFile());
        var decoded = SchemeImports.read(path, RealtyLimits.HARD);
        check(decoded.cells().get(0).state().is(Blocks.GRANITE)
                && decoded.cells().get(1).state().is(Blocks.CRACKED_STONE_BRICKS), "legacy metadata survives mapping");
        check(decoded.airPositions().equals(java.util.List.of(new BlockPos(1,0,0))), "legacy alpha air");
        tag.putByteArray("AddBlocks", new byte[]{16,0});
        NbtIo.writeCompressed(tag, path.toFile());
        invalid(path, "Unknown MCEdit block ID 256"); // odd cell uses high nibble
        tag.putByteArray("AddBlocks", new byte[]{1,0});
        NbtIo.writeCompressed(tag, path.toFile());
        invalid(path, "Unknown MCEdit block ID 257"); // even cell uses low nibble
    }


    private static void checksClassicPottedPlants(Path path) throws Exception {
        var tag = new CompoundTag();
        tag.putString("Materials", "Alpha");
        dims(tag, 4, 1, 1);
        tag.putInt("WEOffsetX", -3);
        tag.putInt("WEOffsetY", 4);
        tag.putInt("WEOffsetZ", 8);
        tag.putByteArray("Blocks", new byte[]{(byte)140, (byte)140, (byte)140, 1});
        tag.putByteArray("Data", new byte[]{0, 0, 0, 1});
        var tiles = new ListTag();
        var orchid = legacyFlowerPot(0, "minecraft:flower_pot");
        orchid.putString("Item", "minecraft:red_flower");
        orchid.putInt("Data", 1);
        tiles.add(orchid);
        var cactus = legacyFlowerPot(1, "FlowerPot");
        cactus.putShort("Item", (short)81);
        cactus.putInt("Data", 0);
        tiles.add(cactus);
        tag.put("TileEntities", tiles);

        NbtIo.writeCompressed(tag, path.toFile());
        var blueprint = SchemeImports.read(path, RealtyLimits.HARD);
        Map<BlockPos, BlockState> states = new HashMap<>();
        for (var cell : blueprint.cells()) states.put(cell.pos(), cell.state());
        check(states.get(new BlockPos(-3,4,8)).is(Blocks.POTTED_BLUE_ORCHID), "legacy named orchid");
        check(states.get(new BlockPos(-2,4,8)).is(Blocks.POTTED_CACTUS), "legacy numeric cactus");
        check(states.get(new BlockPos(-1,4,8)).is(Blocks.FLOWER_POT), "legacy empty pot stays empty");
        check(states.get(new BlockPos(0,4,8)).is(Blocks.GRANITE), "legacy nearby ordinary stone");
        check(SchemeImports.readForCatalog(path, RealtyLimits.HARD).cells().equals(blueprint.cells()),
                "the legacy pot appears identically in catalogue and construction");
    }

    private static CompoundTag legacyFlowerPot(int x, String kind) {
        var tile = new CompoundTag();
        tile.putString("id", kind);
        tile.putInt("x", x);
        tile.putInt("y", 0);
        tile.putInt("z", 0);
        return tile;
    }

    private static void readingsForUserFiles(Path folder) throws Exception {
        String base = "medieval-guildhall-8bf2f865";
        var litematic = SchemeImports.read(folder.resolve(base + ".litematic"), RealtyLimits.HARD);
        var origin = normalized(litematic);
        check(litematic.cells().size() > 0, "litematic actual fixture loads");
        for (String extension : new String[]{".litematic", ".nbt", ".schem", ".schematic"}) {
            var file = folder.resolve(base + extension);
            var full = SchemeImports.read(file, RealtyLimits.HARD);
            var preview = SchemeImports.readForCatalog(file, RealtyLimits.HARD);
            check(full.cells().equals(preview.cells()) && preview.airPositions().isEmpty(), "catalog exact: " + extension);
            var observed = normalized(full);
            int matching = 0, differing = 0, extra = 0, missing = 0;
            for (var entry : observed.entrySet()) {
                var old = origin.get(entry.getKey());
                if (old == null) extra++;
                else if (old.equals(entry.getValue())) matching++;
                else differing++;
            }
            for (var pos : origin.keySet()) if (!observed.containsKey(pos)) missing++;
            if (extension.equals(".schematic")) {
                check(full.cells().size() == 2_902 && full.airPositions().size() == 89_978,
                        "legacy exporter retained only what it encoded");
            } else {
                check(observed.equals(origin) && observed.size() == 7_536, "all normalized states agree: " + extension);
                check(full.airPositions().size() == (extension.equals(".nbt") ? 0 : 85_344),
                        "only explicit air is retained: " + extension);
            }
            System.out.printf("%s: %d solids, %d explicit air; normalized vs .litematic: %d identical, %d changed states, %d extra, %d missing.%n",
                    extension, full.cells().size(), full.airPositions().size(), matching, differing, extra, missing);
        }
    }

    private static Map<BlockPos, BlockState> normalized(LitematicReader.Blueprint chosen) {
        int[] min = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
        chosen.visitSolids((x,y,z,s) -> {
            min[0] = Math.min(min[0],x); min[1] = Math.min(min[1],y); min[2] = Math.min(min[2],z);
        });
        var result = new HashMap<BlockPos, BlockState>();
        chosen.visitSolids((x,y,z,s) -> result.put(new BlockPos(x-min[0],y-min[1],z-min[2]),s));
        return result;
    }

    private static ListTag vec(int... values) {
        var list = new ListTag();
        for (int i : values) list.add(IntTag.valueOf(i));
        return list;
    }
    private static CompoundTag state(String id) { var t = new CompoundTag(); t.putString("Name", id); return t; }
    private static CompoundTag entry(int x, int palette) {
        var t = new CompoundTag();
        t.putInt("state", palette);
        t.put("pos", vec(x,0,0));
        return t;
    }
    private static void dims(CompoundTag root, int w, int h, int d) {
        root.putShort("Width", (short)w); root.putShort("Height", (short)h); root.putShort("Length", (short)d);
    }
    private static void tooBig(Path p, LitematicReader.Limit kind) throws Exception {
        try {
            SchemeImports.read(p, RealtyLimits.DEFAULT);
            throw new AssertionError("Oversized file accepted");
        } catch (IOException expected) {
            check(LitematicReader.sizeLimit(expected) == kind, "Expected size cap: " + expected);
        }
    }
    private static void invalid(Path p, String reason) throws Exception {
        try {
            SchemeImports.read(p, RealtyLimits.HARD);
            throw new AssertionError("Invalid input accepted: " + reason);
        } catch (IOException expected) {
            check(expected.getMessage().contains(reason), "Expected " + reason + ": " + expected);
        }
    }
    private static void check(boolean ok, String detail) { if (!ok) throw new AssertionError(detail); }
}

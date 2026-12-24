package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.PortNbt;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;


import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;

public final class LitematicReaderTest {
    private static final String AIR = "minecraft:air";

    private LitematicReaderTest() {}

    public static void main(String[] args) throws IOException {
        var palette = palette("air", "stone", "water", "lava", "oak_planks");
        var root = root();
        var regions = root.getCompoundOrEmpty("Regions");

        // A 3-bit index at slot 21 crosses the 64-bit word boundary.
        int[] states = new int[24];
        states[0] = 1;
        states[21] = 4;
        states[22] = 2;
        states[23] = 3;
        regions.put("signed", region(palette, point(10, -3, 10), point(-24, 1, 1), pack(states, 3)));
        regions.put("overlap", region(palette, point(10, -3, 10), point(1, 1, 1), pack(new int[] {3}, 3)));
        var blueprint = decode(root);
        require(blueprint.name().equals("Harbor"), "schematic title");
        var unnamed = root.copy();
        unnamed.getCompoundOrEmpty("Metadata").putString("Name", "Unnamed");
        require(LitematicReader.decodeGrid(unnamed, "Windmill", LitematicReaderTest::id, AIR::equals)
                .name().equals("Windmill"), "placeholder title uses the file name");
        require(blueprint.cells().size() == 4, "skip air and deduplicate matching overlaps");
        require(blueprint.cells().get(0).pos().equals(new BlockPos(-13, -3, 10)), "negative size origin");
        require(blueprint.cells().get(1).state().equals("minecraft:oak_planks"), "cross-word palette index");
        require(blueprint.cells().get(2).state().equals("minecraft:water"), "water retained");
        require(blueprint.cells().get(3).state().equals("minecraft:lava"), "lava retained");

        var file = Files.createTempFile("eco-schematic-test-", ".litematic");
        try {
            NbtIo.writeCompressed(root, file);
            require(blueprint.equals(LitematicReader.readGrid(file, LitematicReaderTest::id, AIR::equals)), "gzip file import");
        } finally {
            Files.deleteIfExists(file);
        }

        var conflict = root.copy();
        conflict.getCompoundOrEmpty("Regions").put("overlap",
                region(palette, point(10, -3, 10), point(1, 1, 1), pack(new int[] {1}, 3)));
        rejects(conflict, "conflict");
        var invalidIndex = root.copy();
        invalidIndex.getCompoundOrEmpty("Regions").getCompoundOrEmpty("overlap").putLongArray("BlockStates", new long[] {7});
        rejects(invalidIndex, "palette index");
        var truncated = root.copy();
        truncated.getCompoundOrEmpty("Regions").getCompoundOrEmpty("signed").putLongArray("BlockStates", new long[] {0});
        rejects(truncated, "grid length");
        var newer = root.copy();
        newer.putInt("MinecraftDataVersion", SharedConstants.WORLD_VERSION + 1);
        rejects(newer, "newer Minecraft");
        var v7 = root.copy();
        v7.putInt("Version", 7);
        v7.putInt("SubVersion", 1);
        require(decode(v7).equals(blueprint), "1.21.1 v7/sub1 grid unchanged");
        v7.putInt("SubVersion", 2);
        rejects(v7, "Unsupported .litematic subversion");
        v7.putInt("SubVersion", 1);
        v7.putInt("MinecraftDataVersion", SharedConstants.WORLD_VERSION + 1);
        rejects(v7, "newer Minecraft");
        v7.putInt("MinecraftDataVersion", SharedConstants.WORLD_VERSION);
        v7.putInt("Version", 8);
        rejects(v7, "Unsupported .litematic version");
        explicitAirRegions();
        containerDataIsIgnored();
        if (args.length == 1) {
            var real = LitematicReader.readGrid(java.nio.file.Path.of(args[0]), LitematicReaderTest::id,
                    LitematicReaderTest::skipForClearing, LitematicReaderTest::isAir);
            System.out.println("Local schematic: " + real.cells().size() + " solids, "
                    + real.airPositions().size() + " explicit air positions.");
        }
        System.out.println("Litematic import checks passed.");
    }

    private static void containerDataIsIgnored() throws IOException {
        var tag = root();
        var room = region(palette("air", "barrel"), point(0,0,0), point(1,1,1), pack(new int[] {1},2));
        tag.getCompoundOrEmpty("Regions").put("barrel",room);
        var clean = decode(tag);
        var data = point(0,0,0);
        data.putString("id","minecraft:barrel");
        var item = new CompoundTag();
        item.putByte("Slot",(byte)0);
        item.putByte("Count",(byte)1);
        item.putString("id","minecraft:diamond");
        var items = new ListTag();
        items.add(item);
        data.put("Items",items);
        data.putString("LootTable","minecraft:chests/simple_dungeon");
        var tiles = new ListTag();
        tiles.add(data);
        room.put("TileEntities",tiles);
        var imported = decode(tag);
        require(imported.equals(clean) && imported.cells().size()==1
                && "minecraft:barrel".equals(imported.cells().get(0).state()),
                "container block is imported without inventory or loot-tag payload");
        require(PortNbt.list(PortNbt.list(room,"TileEntities",10).getCompoundOrEmpty(0),"Items",10).size()==1,
                "import does not change the source tag");
    }

    private static boolean isAir(String id) {
        return AIR.equals(id) || "minecraft:cave_air".equals(id) || "minecraft:void_air".equals(id);
    }

    private static boolean skipForClearing(String id) {
        return isAir(id) || "minecraft:structure_void".equals(id);
    }

    private static void explicitAirRegions() throws IOException {
        var tag = root();
        var regions = tag.getCompoundOrEmpty("Regions");
        var palette = palette("air", "cave_air", "void_air", "structure_void", "stone");
        // Main region occupies X=-1..4. Solids and structure-void from other regions
        // override explicit air, in both sorted decode orders.
        regions.put("a_solid", region(palette, point(1,0,1), point(1,1,1), pack(new int[] {4},3)));
        regions.put("a_keep", region(palette, point(4,0,1), point(1,1,1), pack(new int[] {3},3)));
        regions.put("b_main", region(palette, point(4,0,1), point(-6,1,1), pack(new int[] {0,0,1,2,3,0},3)));
        regions.put("c_solid", region(palette, point(-1,0,1), point(1,1,1), pack(new int[] {4},3)));
        regions.put("c_void_overlap", region(palette, point(3,0,1), point(1,1,1), pack(new int[] {0},3)));
        regions.put("d_outside", region(palette, point(8,0,1), point(1,1,1), pack(new int[] {1},3)));
        regions.put("e_duplicate", region(palette, point(8,0,1), point(1,1,1), pack(new int[] {0},3)));
        regions.put("f_min", region(palette, point(0,-2048,1), point(1,1,1), pack(new int[] {1},3)));
        regions.put("g_max", region(palette, point(0,2048,1), point(1,1,1), pack(new int[] {0},3)));
        var source = Files.createTempFile("eco-full-replace-", ".litematic");
        try {
            NbtIo.writeCompressed(tag, source);
            var grid = LitematicReader.readGrid(source, LitematicReaderTest::id,
                    LitematicReaderTest::skipForClearing, LitematicReaderTest::isAir);
            require(grid.cells().size() == 2, "solid material counts stay unchanged");
            var expected = java.util.List.of(new BlockPos(0,-2048,1), new BlockPos(0,0,1),
                    new BlockPos(2,0,1), new BlockPos(8,0,1), new BlockPos(0,2048,1));
            require(grid.airPositions().equals(expected), "air kinds only, deduplicated; no region gaps, void or solids");
            var blueprint = new LitematicReader.Blueprint("test", java.util.List.of(), grid.airPositions());
            var origin = new BlockPos.MutableBlockPos(10,64,20);
            var rotated = RealtyPose.transformAir(blueprint, origin, 1, true);
            origin.set(0,0,0); // lazy transform must capture the anchor at the time of the request
            require(rotated.get(2).equals(new BlockPos(9,64,18)), "mirrored, rotated and translated air");
            var at = new BlockPos(10,64,20);
            require(RealtyPose.transformAir(blueprint, at, -1, false).get(2).equals(new BlockPos(11,64,18)),
                    "counterclockwise air rotation");
            require(RealtyPose.transformAir(blueprint, at, 2, false).get(2).equals(new BlockPos(8,64,19)),
                    "half-turn air rotation");
            require(RealtyPose.transformAir(blueprint, at, 0, false).get(2).equals(new BlockPos(12,64,21)),
                    "unrotated air placement");
        } finally {
            Files.deleteIfExists(source);
        }
    }

    private static CompoundTag root() {
        var tag = new CompoundTag();
        tag.putInt("Version", 6);
        tag.putInt("MinecraftDataVersion", SharedConstants.WORLD_VERSION);
        tag.put("Regions", new CompoundTag());
        var metadata = new CompoundTag();
        metadata.putString("Name", "Harbor");
        tag.put("Metadata", metadata);
        return tag;
    }

    private static CompoundTag point(int x, int y, int z) {
        var tag = new CompoundTag();
        tag.putInt("x", x); tag.putInt("y", y); tag.putInt("z", z);
        return tag;
    }

    private static CompoundTag region(ListTag palette, CompoundTag position, CompoundTag size, long[] words) {
        var tag = new CompoundTag();
        tag.put("BlockStatePalette", palette);
        tag.put("Position", position);
        tag.put("Size", size);
        tag.putLongArray("BlockStates", words);
        return tag;
    }

    private static ListTag palette(String... names) {
        var list = new ListTag();
        Arrays.stream(names).forEach(name -> {
            var state = new CompoundTag();
            state.putString("Name", "minecraft:" + name);
            list.add(state);
        });
        return list;
    }

    private static long[] pack(int[] values, int bits) {
        long[] result = new long[(values.length * bits + 63) / 64];
        for (int i = 0; i < values.length; i++) {
            // Write one bit at a time to keep this fixture independent of the decoder.
            for (int b = 0; b < bits; b++) {
                int target = i * bits + b;
                if ((values[i] & (1 << b)) != 0) result[target / 64] |= 1L << (target % 64);
            }
        }
        return result;
    }

    // Exercise the real NBT/container reader without requiring Minecraft's transformed registries.
    private static LitematicReader.GridBlueprint<String> decode(CompoundTag root) throws IOException {
        return LitematicReader.decodeGrid(root, "Fallback", LitematicReaderTest::id, AIR::equals);
    }

    private static String id(CompoundTag state) {
        return state.getStringOr("Name","");
    }

    private static void rejects(CompoundTag root, String expected) throws IOException {
        try {
            decode(root);
        } catch (IOException e) {
            require(e.getMessage().contains(expected), "expected " + expected + ", got " + e.getMessage());
            return;
        }
        throw new AssertionError("Invalid fixture was accepted: " + expected);
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new AssertionError(message);
    }
}

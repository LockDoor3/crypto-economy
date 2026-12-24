package com.sss.cryptoeconomy.realty;

import net.minecraft.SharedConstants;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ComparatorMode;
import net.minecraft.world.level.block.state.properties.RedstoneSide;

import java.nio.file.Files;
import java.util.List;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;

public final class RealtyRedstoneImportTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null, true);
        BuiltInRegistries.bootStrap();

        var wire = Blocks.REDSTONE_WIRE.defaultBlockState().setValue(NORTH_REDSTONE, RedstoneSide.UP)
                .setValue(EAST_REDSTONE, RedstoneSide.SIDE);
        check(LitematicReader.inactiveRedstoneState(wire.setValue(POWER, 9)) == wire,
                "wire power clears without losing connection geometry");
        var repeater = Blocks.REPEATER.defaultBlockState().setValue(HORIZONTAL_FACING, Direction.WEST).setValue(DELAY, 4);
        check(LitematicReader.inactiveRedstoneState(repeater.setValue(POWERED, true).setValue(LOCKED, true)) == repeater,
                "repeater starts idle and unlocked without losing facing or delay");
        var comparator = Blocks.COMPARATOR.defaultBlockState().setValue(HORIZONTAL_FACING, Direction.EAST)
                .setValue(net.minecraft.world.level.block.ComparatorBlock.MODE, ComparatorMode.SUBTRACT);
        check(LitematicReader.inactiveRedstoneState(comparator.setValue(POWERED, true)) == comparator,
                "comparator starts idle without losing facing or mode");
        var lamp = Blocks.REDSTONE_LAMP.defaultBlockState();
        check(LitematicReader.inactiveRedstoneState(lamp.setValue(LIT, true)) == lamp, "lamp starts unlit");
        for (var piston : List.of(Blocks.PISTON, Blocks.STICKY_PISTON)) {
            var retracted = piston.defaultBlockState().setValue(FACING, Direction.UP);
            check(LitematicReader.inactiveRedstoneState(retracted.setValue(EXTENDED, true)) == retracted,
                    "piston starts retracted and keeps facing");
        }
        check(LitematicReader.inactiveRedstoneState(Blocks.OBSERVER.defaultBlockState().setValue(POWERED, true))
                == Blocks.OBSERVER.defaultBlockState(), "observer starts with no pulse");
        var torch = Blocks.REDSTONE_WALL_TORCH.defaultBlockState().setValue(HORIZONTAL_FACING, Direction.EAST);
        check(LitematicReader.inactiveRedstoneState(torch.setValue(LIT, false)) == torch, "wall torch keeps facing");
        var lever = Blocks.LEVER.defaultBlockState().setValue(POWERED, true);
        var trapdoor = Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(OPEN, true).setValue(POWERED, true);
        check(LitematicReader.inactiveRedstoneState(lever) == lever && LitematicReader.inactiveRedstoneState(trapdoor) == trapdoor,
                "player-selected switches and trapdoors are retained");
        check(LitematicReader.inactiveRedstoneState(Blocks.LIGHT_WEIGHTED_PRESSURE_PLATE.defaultBlockState()
                .setValue(POWER, 12)).getValue(POWER) == 0, "pressure plate has no weight from source world");
        var inverted = Blocks.DAYLIGHT_DETECTOR.defaultBlockState().setValue(INVERTED, true);
        check(LitematicReader.inactiveRedstoneState(inverted.setValue(POWER, 12)) == inverted,
                "daylight detector keeps inversion without importing measured light");

        // New native 26.3 copper variants inherit the same derived lightning pulse. Preserve their block ID,
        // facing and waterlogged state while clearing only POWERED as for the original 1.21.1 rod.
        int lightningRods=0;
        for(var block : BuiltInRegistries.BLOCK) {
            if (!(block instanceof net.minecraft.world.level.block.LightningRodBlock)
                    || !"minecraft".equals(BuiltInRegistries.BLOCK.getKey(block).getNamespace())) continue;
            var rod=block.defaultBlockState().setValue(FACING,Direction.WEST).setValue(WATERLOGGED,true).setValue(POWERED,false);
            check(LitematicReader.inactiveRedstoneState(rod.setValue(POWERED,true))==rod,"rod preserves oxidation, wax, facing and water");
            var imported=LitematicReader.blockState(net.minecraft.nbt.NbtUtils.writeBlockState(rod.setValue(POWERED,true)),SharedConstants.WORLD_VERSION);
            check(imported==rod,"native imported rod starts idle");lightningRods++;
        }
        check(lightningRods==8,"all 8 vanilla rod states covered");
        checkFormats(wire);
        System.out.println("Redstone placement defaults verified for all four importer containers.");
    }

    private static void checkFormats(BlockState expected) throws Exception {
        for (String extension : List.of(".litematic", ".nbt", ".schem", ".schematic")) {
            var file = Files.createTempFile("eco-redstone-import-", extension);
            try {
                CompoundTag data = switch (extension) {
                    case ".litematic" -> litematic();
                    case ".nbt" -> structure();
                    case ".schem" -> sponge();
                    default -> classic();
                };
                NbtIo.writeCompressed(data, file);
                var built = SchemeImports.read(file, RealtyLimits.HARD);
                var preview = SchemeImports.readForCatalog(file, RealtyLimits.HARD);
                check(built.cells().size() == 1 && preview.cells().equals(built.cells()), "same wire across paths: " + extension);
                var cell = built.cells().get(0);
                check(cell.state().is(Blocks.REDSTONE_WIRE) && cell.state().getValue(POWER) == 0,
                        "stored power is cleared: " + extension + " " + cell.state());
                if (extension.equals(".litematic") || extension.equals(".nbt") || extension.equals(".schem"))
                    check(cell.state() == expected, "modern wire arms preserved: " + extension + " " + cell.state());
            } finally { Files.deleteIfExists(file); }
        }
    }

    private static CompoundTag paletteWire() {
        var tag = new CompoundTag();
        tag.putString("Name", "minecraft:redstone_wire");
        var properties = new CompoundTag();
        properties.putString("power", "9");
        properties.putString("north", "up");
        properties.putString("east", "side");
        tag.put("Properties", properties);
        return tag;
    }

    private static CompoundTag litematic() {
        var tag = new CompoundTag();
        tag.putInt("Version", 6);
        tag.putInt("MinecraftDataVersion", SharedConstants.WORLD_VERSION);
        var regions = new CompoundTag();
        var region = new CompoundTag();
        var palette = new ListTag();
        palette.add(paletteWire());
        region.put("BlockStatePalette", palette);
        region.put("Position", point(0,0,0));
        region.put("Size", point(1,1,1));
        region.putLongArray("BlockStates", new long[]{0});
        regions.put("wire", region);
        tag.put("Regions", regions);
        return tag;
    }

    private static CompoundTag structure() {
        var tag = new CompoundTag();
        tag.putInt("DataVersion", SharedConstants.WORLD_VERSION);
        tag.put("size", vec(1,1,1));
        var palette = new ListTag();
        palette.add(paletteWire());
        tag.put("palette", palette);
        var block = new CompoundTag();
        block.putInt("state", 0);
        block.put("pos", vec(0,0,0));
        var blocks = new ListTag();
        blocks.add(block);
        tag.put("blocks", blocks);
        return tag;
    }

    private static CompoundTag sponge() {
        var tag = dimensioned();
        tag.putInt("Version", 2);
        tag.putInt("DataVersion", SharedConstants.WORLD_VERSION);
        var palette = new CompoundTag();
        palette.putInt("minecraft:redstone_wire[north=up,east=side,power=9]", 0);
        tag.putInt("PaletteMax", 1);
        tag.put("Palette", palette);
        tag.putByteArray("BlockData", new byte[]{0});
        return tag;
    }

    private static CompoundTag classic() {
        var tag = dimensioned();
        tag.putString("Materials", "Alpha");
        tag.putByteArray("Blocks", new byte[]{55});
        tag.putByteArray("Data", new byte[]{9});
        return tag;
    }

    private static CompoundTag dimensioned() {
        var tag = new CompoundTag();
        tag.putShort("Width", (short) 1);
        tag.putShort("Height", (short) 1);
        tag.putShort("Length", (short) 1);
        return tag;
    }

    private static CompoundTag point(int x, int y, int z) {
        var tag = new CompoundTag();
        tag.putInt("x", x); tag.putInt("y", y); tag.putInt("z", z);
        return tag;
    }

    private static ListTag vec(int... xyz) {
        var tag = new ListTag();
        for (int n : xyz) tag.add(IntTag.valueOf(n));
        return tag;
    }

    private static void check(boolean yes, String message) { if (!yes) throw new AssertionError(message); }
}

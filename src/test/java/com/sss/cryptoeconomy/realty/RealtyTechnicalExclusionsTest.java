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

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class RealtyTechnicalExclusionsTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null, true);
        BuiltInRegistries.bootStrap();

        var world=net.minecraft.world.level.EmptyBlockGetter.INSTANCE;
        for(var block : List.of(Blocks.BUDDING_AMETHYST,Blocks.REINFORCED_DEEPSLATE)){
            var before=block.defaultBlockState();check(before.getDestroySpeed(world,BlockPos.ZERO)>=0,"native breakable fixture");
            check("occupied".equals(RealtyBuild.obstacleAfterStorageCheck(world,BlockPos.ZERO,before,false,false)),"Normal preserves occupied reason");
            check("protected_block".equals(RealtyBuild.obstacleAfterStorageCheck(world,BlockPos.ZERO,before,true,false)),"Replace and Full refuse protected removal");
            check("storage_or_device".equals(RealtyBuild.obstacleAfterStorageCheck(world,BlockPos.ZERO,before,true,true)),"storage still wins");
        }
        check(RealtyBuild.obstacleAfterStorageCheck(world,BlockPos.ZERO,Blocks.STONE.defaultBlockState(),true,false)==null,"stone replacement stays allowed");

        for (var block : List.of(Blocks.PISTON_HEAD, Blocks.MOVING_PISTON, Blocks.BEDROCK, Blocks.BARRIER,
                Blocks.COMMAND_BLOCK, Blocks.REPEATING_COMMAND_BLOCK, Blocks.CHAIN_COMMAND_BLOCK, Blocks.LIGHT))
            check(RealtyTechnicalBlocks.excluded(block.defaultBlockState()), "exclude " + block);
        for (var block : List.of(Blocks.STRUCTURE_VOID, Blocks.STRUCTURE_BLOCK, Blocks.JIGSAW,
                Blocks.END_PORTAL_FRAME, Blocks.REINFORCED_DEEPSLATE, Blocks.BUDDING_AMETHYST,
                Blocks.SPAWNER, Blocks.FROSTED_ICE, Blocks.SUSPICIOUS_SAND, Blocks.SUSPICIOUS_GRAVEL,
                Blocks.INFESTED_STONE, Blocks.INFESTED_DEEPSLATE))
            check(RealtyTechnicalBlocks.unsupportedOutput(block.defaultBlockState()), "exclude " + block);
        for (var block : List.of(Blocks.DRAGON_EGG, Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.FARMLAND,
                Blocks.SNOW, Blocks.ICE, Blocks.REDSTONE_WIRE, Blocks.WALL_TORCH))
            check(!RealtyTechnicalBlocks.unsupportedOutput(block.defaultBlockState()), "preserve " + block);
        for (var block : List.of(Blocks.STICKY_PISTON, Blocks.REDSTONE_WIRE, Blocks.WALL_TORCH,
                Blocks.WATER, Blocks.LAVA, Blocks.DEEPSLATE_REDSTONE_ORE, Blocks.AIR))
            check(!RealtyTechnicalBlocks.excluded(block.defaultBlockState()), "preserve " + block);

        var litematic = new CompoundTag();
        litematic.putInt("Version", 6);
        litematic.putInt("MinecraftDataVersion", SharedConstants.WORLD_VERSION);
        var regions = new CompoundTag();
        // X=1 is a piston head, covered by explicit air in another region. It is not clearable.
        regions.put("main", region(0, List.of("stone", "piston_head", "air"), 0 | (1 << 2) | (2 << 4)));
        regions.put("overlap", region(1, List.of("air"), 0));
        litematic.put("Regions", regions);
        verify(".litematic", litematic);

        var nbt = new CompoundTag();
        nbt.putInt("DataVersion", SharedConstants.WORLD_VERSION);
        nbt.put("size", vec(3, 1, 1));
        nbt.put("palette", palette(List.of("stone", "command_block", "air")));
        var states = new ListTag();
        for (int i = 0; i < 3; i++) {
            var entry = new CompoundTag();
            entry.put("pos", vec(i, 0, 0)); entry.putInt("state", i); states.add(entry);
        }
        nbt.put("blocks", states);
        verify(".nbt", nbt);
        for(String technical:List.of("structure_void","light","frosted_ice","suspicious_sand","infested_stone")){
            nbt.put("palette",palette(List.of("stone",technical,"air")));
            verify(".nbt",nbt);
            regions.put("main", region(0, List.of("stone", technical, "air"), 0 | (1 << 2) | (2 << 4)));
            verify(".litematic",litematic);
        }

        var sponge = new CompoundTag();
        sponge.putInt("Version", 2);
        sponge.putInt("DataVersion", SharedConstants.WORLD_VERSION);
        dimensions(sponge);
        var names = new CompoundTag();
        names.putInt("minecraft:stone", 0); names.putInt("minecraft:barrier", 1); names.putInt("minecraft:air", 2);
        sponge.putInt("PaletteMax", 3);
        sponge.put("Palette", names);
        sponge.putByteArray("BlockData", new byte[]{0, 1, 2});
        verify(".schem", sponge);

        var classic = new CompoundTag();
        classic.putString("Materials", "Alpha");
        dimensions(classic);
        classic.putByteArray("Blocks", new byte[]{1, 7, 0}); // stone, bedrock, air
        classic.putByteArray("Data", new byte[]{0, 0, 0});
        verify(".schematic", classic);

        regions.put("main", region(0, List.of("bubble_column", "fire", "air"), 0 | (1 << 2) | (2 << 4)));
        verify(".litematic", litematic, Blocks.WATER, Blocks.FIRE);
        nbt.put("palette", palette(List.of("bubble_column", "soul_fire", "air")));
        verify(".nbt", nbt, Blocks.WATER, Blocks.SOUL_FIRE);
        var derived = new CompoundTag();
        derived.putInt("minecraft:bubble_column[drag=true]", 0);
        derived.putInt("minecraft:soul_fire", 1);
        derived.putInt("minecraft:air", 2);
        sponge.put("Palette", derived);
        verify(".schem", sponge, Blocks.WATER, Blocks.SOUL_FIRE);
        classic.putByteArray("Blocks", new byte[]{1, 51, 0}); // stone, fire, air
        verify(".schematic", classic, Blocks.STONE, Blocks.FIRE);
        System.out.println("Technical cells are neither order materials nor explicit air; bubble columns retain water.");
    }

    private static void verify(String extension, CompoundTag root) throws Exception {
        verify(extension, root, Blocks.STONE);
    }

    private static void verify(String extension, CompoundTag root, net.minecraft.world.level.block.Block kept, net.minecraft.world.level.block.Block... second) throws Exception {
        Path file = Files.createTempFile("eco-tech-filter-", extension);
        try {
            NbtIo.writeCompressed(root, file);
            var plan = SchemeImports.read(file, RealtyLimits.HARD);
            check(plan.cells().size() == 1 + second.length && plan.cells().get(0).pos().equals(BlockPos.ZERO)
                    && plan.cells().get(0).state().is(kept), "keeps only available solid in " + extension);
            if(second.length>0)check(plan.cells().get(1).pos().equals(new BlockPos(1,0,0)) && plan.cells().get(1).state().is(second[0]),"fire retained in "+extension);
            check(plan.airPositions().equals(List.of(new BlockPos(2, 0, 0))), "only real air clears in " + extension);
            var catalog = SchemeImports.readForCatalog(file, RealtyLimits.HARD);
            check(catalog.cells().equals(plan.cells()) && catalog.airPositions().isEmpty(),
                    "catalog uses same remaining solids in " + extension);
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static CompoundTag region(int x, List<String> names, long bits) {
        var tag = new CompoundTag();
        tag.put("Position", point(x, 0, 0));
        tag.put("Size", point(names.size(), 1, 1));
        tag.put("BlockStatePalette", palette(names));
        tag.putLongArray("BlockStates", new long[]{bits});
        return tag;
    }

    private static CompoundTag point(int x, int y, int z) {
        var tag = new CompoundTag();
        tag.putInt("x", x); tag.putInt("y", y); tag.putInt("z", z);
        return tag;
    }

    private static ListTag palette(List<String> names) {
        var list = new ListTag();
        for (String name : names) {
            var state = new CompoundTag();
            state.putString("Name", "minecraft:" + name);
            list.add(state);
        }
        return list;
    }

    private static ListTag vec(int x, int y, int z) {
        var list = new ListTag();
        list.add(IntTag.valueOf(x)); list.add(IntTag.valueOf(y)); list.add(IntTag.valueOf(z));
        return list;
    }

    private static void dimensions(CompoundTag tag) {
        tag.putShort("Width", (short) 3); tag.putShort("Height", (short) 1); tag.putShort("Length", (short) 1);
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
}

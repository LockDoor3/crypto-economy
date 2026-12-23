package com.sss.cryptoeconomy.realty;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

public final class RealtyPauseCheckpointTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null, true);
        BuiltInRegistries.bootStrap();
        var dir = Files.createTempDirectory("realty-pause-test-");
        try {
            checkRestoration(dir.resolve("old.dat"), false);
            checkRestoration(dir.resolve("packed.dat"), true);
            checkCadence();
        } finally {
            try (var files = Files.list(dir)) {
                for (Path path : files.toList()) Files.deleteIfExists(path);
            }
            Files.deleteIfExists(dir);
        }
        System.out.println("Pause/resume preserves legacy and packed order progress, costs and cadence.");
    }

    private static void checkRestoration(Path file, boolean packed) throws Exception {
        var storeType = Class.forName(RealtyBuild.class.getName() + "$Store");
        var jobType = Class.forName(RealtyBuild.class.getName() + "$Job");
        var openStore = storeType.getDeclaredConstructor(Path.class); openStore.setAccessible(true);
        var makeJob = jobType.getDeclaredConstructor(UUID.class, UUID.class, ResourceKey.class, boolean.class,
                long.class, List.class, String.class, long.class, long.class, boolean.class, boolean.class,
                RealtyPlacementRange.class, long.class, boolean.class);
        makeJob.setAccessible(true);
        var write = storeType.getDeclaredMethod("write", jobType); write.setAccessible(true);
        var loadJob = storeType.getDeclaredField("job"); loadJob.setAccessible(true);
        var pause = jobType.getDeclaredField("manualPause"); pause.setAccessible(true);
        var advance = jobType.getDeclaredMethod("advance"); advance.setAccessible(true);
        var order = jobType.getDeclaredMethod("order", String.class); order.setAccessible(true);
        var status = jobType.getDeclaredMethod("activeStatus"); status.setAccessible(true);
        var request = UUID.randomUUID(); var owner = UUID.randomUUID();
        var range = new RealtyPlacementRange(new BlockPos(10, 64, 10), 200);
        var air = Blocks.AIR.defaultBlockState(); var stone = Blocks.STONE.defaultBlockState();
        List<RealtyBuild.Step> steps = List.of(
                new RealtyBuild.Step(new BlockPos(10, 64, 10), air, stone, 950, 0),
                new RealtyBuild.Step(new BlockPos(11, 64, 10), air, stone, 950, 0));
        if (packed) steps = RealtyPackedPlan.fromSorted(steps);
        var store = openStore.newInstance(file);
        var job = makeJob.newInstance(request, owner, Level.OVERWORLD, false, 1900L, steps, "Pause", 5L, 900L,
                false, true, range, 0L, packed);
        advance.invoke(job);
        pause.setBoolean(job, true);
        write.invoke(store, job);
        store = openStore.newInstance(file); job = loadJob.get(store);
        var paused = (RealtyBuild.Order) order.invoke(job, status.invoke(job));
        if (!paused.status().equals("paused_by_player") || paused.placed() != 1 || paused.spent() != 950 || paused.refund() != 950)
            throw new AssertionError("Pause altered order progress/accounting: " + paused);
        pause.setBoolean(job, false);
        write.invoke(store, job);
        store = openStore.newInstance(file); job = loadJob.get(store);
        if (!"in_progress".equals(status.invoke(job)))
            throw new AssertionError("Resume did not clear the persisted pause");
    }

    private static void checkCadence() {
        var pace = new RealtyBuildPace(250);
        if (pace.dispatch(100) != 0 || pace.dispatch(119) != 250) throw new AssertionError("First interval");
        pace.resetForResume();
        if (pace.dispatch(3_000) != 0 || pace.dispatch(3_018) != 0 || pace.dispatch(3_019) != 250)
            throw new AssertionError("A resumed order did not start a fresh interval");
    }
}

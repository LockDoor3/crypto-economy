package com.sss.cryptoeconomy.realty;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.SharedConstants;
import net.minecraft.util.Util;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.storage.ChunkScanAccess;

public final class RealtyChunkReadinessTest {
    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        try { verify(); }
        finally { Util.shutdownExecutors(); }
    }

    private static void verify() throws Exception {
        SharedConstants.tryDetectVersion();
        var initialized = Bootstrap.class.getDeclaredField("isBootstrapped");
        initialized.setAccessible(true);
        initialized.setBoolean(null, true);
        BuiltInRegistries.bootStrap();
        var chunk = new ChunkPos(-1, 34); // A negative world coordinate must still use the correct header slot.
        var calls = new AtomicInteger();
        var scans = new AtomicInteger();
        var dir = Files.createTempDirectory("realty-chunk-readiness-");
        var region = dir.resolve("r.-1.1.mca");
        try {
            ChunkScanAccess scanner = (pos, visitor) -> {
                calls.incrementAndGet();
                var tag = new CompoundTag();
                tag.putString("Status", scans.get() == 0 ? "minecraft:full" : "minecraft:noise");
                tag.acceptAsRoot(visitor);
                return CompletableFuture.completedFuture(null);
            };
            var missing = RealtyChunkReadiness.inspectSaved(region, chunk, scanner).get(5, TimeUnit.SECONDS);
            check(missing == RealtyChunkReadiness.Evidence.NO_RECORD && calls.get() == 0 && Files.notExists(region),
                    "absent region classified without opening its scanner or creating files");
            byte[] data = new byte[4096 * 3];
            Files.write(region, data);
            var absentSlot = RealtyChunkReadiness.inspectSaved(region, chunk, scanner).get(5, TimeUnit.SECONDS);
            check(absentSlot == RealtyChunkReadiness.Evidence.NO_RECORD && calls.get() == 0,
                    "absent chunk slot is distinct from a saved full chunk");
            int offset = 4 * (31 + 32 * 2);
            ByteBuffer.wrap(data).putInt(offset, (2 << 8) | 1);
            Files.write(region, data);
            var full = RealtyChunkReadiness.inspectSaved(region, chunk, scanner).get(5, TimeUnit.SECONDS);
            check(full == RealtyChunkReadiness.Evidence.FULL && calls.get() == 1
                    && full.reason().equals(RealtyChunkReadiness.UNLOADED), "saved full but not loaded");
            scans.incrementAndGet();
            var incomplete = RealtyChunkReadiness.inspectSaved(region, chunk, scanner).get(5, TimeUnit.SECONDS);
            check(incomplete == RealtyChunkReadiness.Evidence.INCOMPLETE && calls.get() == 2
                    && incomplete.reason().equals(RealtyChunkReadiness.NOT_GENERATED), "known partial generation");
            var unavailable = RealtyChunkReadiness.inspectSaved(region, chunk,
                    (pos, visitor) -> CompletableFuture.failedFuture(new IOException("fixture read failure"))).get(5, TimeUnit.SECONDS);
            check(unavailable == RealtyChunkReadiness.Evidence.UNKNOWN
                    && unavailable.reason().equals(RealtyChunkReadiness.UNLOADED), "read failure is not 'not generated'");
            for (String partial : java.util.List.of("minecraft:terrain", "minecraft:noise", "minecraft:surface", "minecraft:carvers")) {
                var old = new CompoundTag();
                old.putString("Status", partial);
                check(RealtyChunkReadiness.savedStatus(old) == RealtyChunkReadiness.Evidence.INCOMPLETE, partial);
            }
            var unknownTag = new CompoundTag();
            unknownTag.putString("Status", "example:unknown");
            check(RealtyChunkReadiness.savedStatus(unknownTag) == RealtyChunkReadiness.Evidence.UNKNOWN,
                    "an unrecognized on-disk status must not use the chunk registry's default");
            Files.write(region, new byte[16]);
            check(RealtyChunkReadiness.inspectSaved(region, chunk, scanner).get(5, TimeUnit.SECONDS)
                    == RealtyChunkReadiness.Evidence.UNKNOWN && calls.get() == 2, "truncated header is not a missing chunk");
            check(!RealtyChunkReadiness.terrainIssue("too_far") && !RealtyChunkReadiness.terrainIssue("outside_world"),
                    "terrain status is independent of the two placement boundaries");
        } finally {
            Files.deleteIfExists(region);
            Files.deleteIfExists(dir);
        }
        System.out.println("Missing, partially generated, saved full and unknown chunk metadata are distinguished without loading terrain.");
    }

    private static void check(boolean pass, String detail) {
        if (!pass) throw new AssertionError(detail);
    }
}

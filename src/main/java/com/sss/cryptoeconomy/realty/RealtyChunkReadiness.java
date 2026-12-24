package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.PortNbt;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import net.minecraft.util.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.visitors.CollectFields;
import net.minecraft.nbt.visitors.FieldSelector;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkScanAccess;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;

/** Reads existing readiness only. A preview never tickets, loads or generates a chunk. */
final class RealtyChunkReadiness {
    static final String UNLOADED = "unloaded";
    static final String NOT_GENERATED = "not_generated";
    private static final long RECHECK_MILLIS = 2_500, MOVE_COOLDOWN_MILLIS = 200;
    private static final int SECTOR_BYTES = 4096;
    private static final WeakHashMap<ServerLevel, Probe> PROBES = new WeakHashMap<>();

    private RealtyChunkReadiness() {}

    static boolean terrainIssue(String reason) {
        return UNLOADED.equals(reason) || NOT_GENERATED.equals(reason);
    }

    /** hasChunkAt on this Forge version can mean there is a ticket, not a finished level chunk. */
    static LevelChunk loadedChunk(ServerLevel level, BlockPos pos) {
        return level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()),
                SectionPos.blockToSectionCoord(pos.getZ()));
    }

    /**
     * Positive chunk handles may be reused within one uninterrupted server-thread survey slice.
     * Never keep this across ticks, never cache a missing chunk and never acquire tickets.
     * The block state, world bounds, permissions and obstruction are still checked per cell.
     */
    static final class SurveyChunks<T> {
        private final java.util.function.Function<BlockPos,T> source;
        private final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<T> loaded =
                new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>(16);
        SurveyChunks(java.util.function.Function<BlockPos,T> source){this.source=source;}
        T read(BlockPos pos){
            long key=ChunkPos.pack(SectionPos.blockToSectionCoord(pos.getX()),SectionPos.blockToSectionCoord(pos.getZ()));
            var found=loaded.get(key);if(found!=null)return found;
            found=source.apply(pos);
            if(found!=null&&loaded.size()<64)loaded.put(key,found);
            return found;
        }
    }

    /** Called only after loadedChunk returned null, and before any query for block contents. */
    static String missingReason(ServerLevel level, BlockPos pos) {
        var chunk = ChunkPos.containing(pos);
        try {
            // This consults only already-completed futures, including a partially generated in-memory chunk.
            var lightChunk = level.getChunkSource().getChunkForLighting(chunk.x(), chunk.z());
            if (lightChunk instanceof ChunkAccess access)
                return access.getPersistedStatus().isOrAfter(ChunkStatus.FULL) ? UNLOADED : NOT_GENERATED;
        } catch (RuntimeException unavailable) {
            return UNLOADED;
        }
        return savedEvidence(level, chunk).reason();
    }

    enum Evidence {
        FULL, INCOMPLETE, NO_RECORD, UNKNOWN;
        String reason() { return this == INCOMPLETE || this == NO_RECORD ? NOT_GENERATED : UNLOADED; }
    }

    private static final class Probe {
        ChunkPos position;
        long started;
        CompletableFuture<Evidence> pending;
        Evidence previous = Evidence.UNKNOWN;
    }

    /** One outstanding metadata lookup and one retained result per live server dimension. Never joins. */
    private static synchronized Evidence savedEvidence(ServerLevel level, ChunkPos pos) {
        var probe = PROBES.computeIfAbsent(level, key -> new Probe());
        boolean same = pos.equals(probe.position);
        long now = Util.getMillis();
        var last = same && probe.pending != null ? probe.pending.getNow(probe.previous) : Evidence.UNKNOWN;
        if (probe.pending != null && (!probe.pending.isDone()
                || now - probe.started < (same ? RECHECK_MILLIS : MOVE_COOLDOWN_MILLIS))) return last;
        var folder = DimensionType.getStorageFolder(level.dimension(),
                level.getServer().getWorldPath(LevelResource.ROOT)).resolve("region");
        Path region = folder.resolve("r." + pos.getRegionX() + "." + pos.getRegionZ() + ".mca");
        var scanner = level.getChunkSource().chunkScanner();
        probe.position = pos;
        probe.started = now;
        probe.previous = last;
        probe.pending = inspectSaved(region, pos, scanner);
        return last;
    }

    static CompletableFuture<Evidence> inspectSaved(Path file, ChunkPos pos, ChunkScanAccess scanner) {
        return CompletableFuture.supplyAsync(() -> regionEntry(file, pos), Util.ioPool()).thenCompose(entry -> {
            if (entry == RegionEntry.ABSENT) return CompletableFuture.completedFuture(Evidence.NO_RECORD);
            if (entry != RegionEntry.PRESENT) return CompletableFuture.completedFuture(Evidence.UNKNOWN);
            // Vanilla's scanner can create an empty region when called blindly. Call it for an existing slot only,
            // through the server's own storage worker, and collect just Status (not block or entity data).
            var status = new CollectFields(new FieldSelector(StringTag.TYPE, "Status"),
                    new FieldSelector("Level", StringTag.TYPE, "Status"));
            return scanner.scanChunk(pos, status).thenApply(ignored -> savedStatus(status.getResult()));
        }).exceptionally(error -> Evidence.UNKNOWN);
    }

    private enum RegionEntry { ABSENT, PRESENT, UNKNOWN }

    private static RegionEntry regionEntry(Path path, ChunkPos pos) {
        try (var file = FileChannel.open(path, StandardOpenOption.READ, LinkOption.NOFOLLOW_LINKS)) {
            long length = file.size();
            if (length < 2 * SECTOR_BYTES) return RegionEntry.UNKNOWN;
            // Each Anvil region's first 4 KiB is the offset table for its 32 x 32 chunk slots.
            long offset = 4L * (pos.getRegionLocalX() + 32 * pos.getRegionLocalZ());
            var bytes = ByteBuffer.allocate(4);
            while (bytes.hasRemaining())
                if (file.read(bytes, offset + bytes.position()) <= 0) return RegionEntry.UNKNOWN;
            int value = bytes.flip().getInt();
            if (value == 0) return RegionEntry.ABSENT;
            int sector = value >>> 8, count = value & 255;
            return sector >= 2 && count > 0 && (long)sector * SECTOR_BYTES < length
                    ? RegionEntry.PRESENT : RegionEntry.UNKNOWN;
        } catch (NoSuchFileException missing) {
            return RegionEntry.ABSENT;
        } catch (IOException | RuntimeException unavailable) {
            return RegionEntry.UNKNOWN;
        }
    }

    static Evidence savedStatus(Tag value) {
        if (!(value instanceof CompoundTag tag)) return Evidence.UNKNOWN;
        if (!PortNbt.contains(tag,"Status", Tag.TAG_STRING)) tag = tag.getCompoundOrEmpty("Level");
        if (!PortNbt.contains(tag,"Status", Tag.TAG_STRING)) return Evidence.UNKNOWN;
        var id = Identifier.tryParse(tag.getStringOr("Status",""));
        // The metadata scanner runs before vanilla fixes the saved chunk. All three statuses
        // merged by 26.3's MergeTerrainChunkStatusFix still represent incomplete old terrain.
        if (id != null && id.getNamespace().equals("minecraft") && switch (id.getPath()) {
            case "noise", "surface", "carvers" -> true;
            default -> false;
        }) return Evidence.INCOMPLETE;
        var statuses = BuiltInRegistries.CHUNK_STATUS;
        if (id == null || !statuses.containsKey(id)) return Evidence.UNKNOWN; // do not use the registry default
        return statuses.getValue(id).isOrAfter(ChunkStatus.FULL) ? Evidence.FULL : Evidence.INCOMPLETE;
    }
}

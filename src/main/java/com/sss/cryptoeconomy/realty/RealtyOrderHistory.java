package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.PortNbt;

import java.io.DataInputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

/** Bounded, per-world/per-owner terminal receipts. The active order lives in the placement manifest. */
final class RealtyOrderHistory {
    private static final int LIMIT = 200;
    // Version 1 (no marker) accumulated only "completed". Keep that lifetime baseline.
    private static final int ACHIEVEMENT_POLICY = 2;
    private static final String POLICY_TAG = "achievementPolicy";
    private static final long MAX_BYTES = 2L * 1024 * 1024;
    private static final Logger LOG = LogUtils.getLogger();
    private final Path file;
    private final UUID owner;
    private List<RealtyBuild.Order> rows;
    private long completedCount;
    private BigInteger completedSpent;
    record AchievementTotals(long completed, BigInteger spent) {}
    AchievementTotals achievementTotals(){return new AchievementTotals(completedCount,completedSpent);}
    private final java.util.Map<UUID, List<RealtyBuild.HistorySpeed>> speeds = new java.util.HashMap<>();
    private static final int MAX_SPEED_RECEIPTS = 129;
    private static final long MAX_DECODED_BYTES = 2L * 1024 * 1024;

    private RealtyOrderHistory(Path file, UUID owner, List<RealtyBuild.Order> rows) {
        this.file = file;
        this.owner = owner;
        this.rows = List.copyOf(rows);
        completedCount = 0;
        completedSpent = BigInteger.ZERO;
        for (var row : rows) {
            if (countsForAchievement(row)) {
                completedCount++;
                completedSpent = completedSpent.add(BigInteger.valueOf(row.spent()));
            }
        }
    }

    private static boolean countsForAchievement(RealtyBuild.Order row) {
        // A terminal partial build is successful, but 100% skipped/refunded is not a build.
        return RealtyBuild.successfulStatus(row.status()) && row.placed() > 0;
    }

    /** Retain lifetime totals beyond the visible history; migrate only provable legacy receipts. */
    private void readAchievementTotals(CompoundTag tag) throws IOException {
        boolean marked = tag.contains(POLICY_TAG);
        if (marked && (!PortNbt.contains(tag, POLICY_TAG, Tag.TAG_INT)
                || tag.getIntOr(POLICY_TAG, 0) != ACHIEVEMENT_POLICY))
            throw new IOException("Unknown realty achievement policy");
        if (!marked && !tag.contains("achievementCompleted") && !tag.contains("achievementSpent"))
            return; // Pre-achievement file: constructor summed the visible receipts.
        long savedCount = tag.getLongOr("achievementCompleted", -1L);
        String value = tag.getStringOr("achievementSpent", "");
        if (!value.matches("[0-9]{1,80}")) throw new IOException("Invalid realty achievement total");
        BigInteger savedSpent = new BigInteger(value);

        long missingCount = 0;
        BigInteger missingSpent = BigInteger.ZERO;
        if (!marked) {
            for (var row : rows) {
                if ("completed_partial".equals(row.status()) && countsForAchievement(row)) {
                    missingCount++;
                    missingSpent = missingSpent.add(BigInteger.valueOf(row.spent()));
                }
            }
        }
        // Validate legacy totals only against rows that the legacy policy actually counted.
        if (savedCount < completedCount - missingCount
                || savedSpent.compareTo(completedSpent.subtract(missingSpent)) < 0)
            throw new IOException("Invalid realty achievement total");
        completedCount = savedCount > Long.MAX_VALUE - missingCount ? Long.MAX_VALUE : savedCount + missingCount;
        completedSpent = savedSpent.add(missingSpent);
        // No write on a read. Every future write atomically commits the totals AND their policy.
    }

    static RealtyOrderHistory open(Path folder, UUID owner) throws IOException {
        Path file = folder.resolve(owner + ".dat");
        if (!Files.exists(file)) return new RealtyOrderHistory(file, owner, List.of());
        if (!Files.isRegularFile(file) || Files.size(file) > MAX_BYTES)
            throw new IOException("Realty history file is invalid");
        try (var input = new DataInputStream(new GZIPInputStream(Files.newInputStream(file)))) {
            CompoundTag tag = NbtIo.read(input, NbtAccounter.create(MAX_DECODED_BYTES));
            if (tag == null || tag.getIntOr("version",0) != 1 || !owner.equals(PortNbt.uuid(tag,"owner"))
                    || !PortNbt.contains(tag,"orders", Tag.TAG_LIST)) throw new IOException("Invalid realty history header");
            ListTag items = PortNbt.list(tag,"orders", Tag.TAG_COMPOUND);
            if (items.size() > LIMIT || ((ListTag) tag.get("orders")).size() != items.size())
                throw new IOException("Invalid realty history length");
            var rows = new ArrayList<RealtyBuild.Order>(items.size());
            var ids = new HashSet<UUID>();
            var archivedSpeeds = new java.util.HashMap<UUID, List<RealtyBuild.HistorySpeed>>();
            for (int i = 0; i < items.size(); i++) {
                CompoundTag entry = items.getCompoundOrEmpty(i);
                var row = new RealtyBuild.Order(PortNbt.uuid(entry,"id"), RealtyBuild.cleanName(entry.getStringOr("name","")),
                        entry.getStringOr("status",""), entry.getIntOr("placed",0), entry.getIntOr("blocks",0), entry.getLongOr("charged",0L),
                        entry.getLongOr("spent",0L), entry.getLongOr("refund",0L), entry.getLongOr("time",0L),
                        PortNbt.contains(entry,"laborRate", Tag.TAG_LONG) ? entry.getLongOr("laborRate",0L) : -1,
                        entry.getIntOr("clears",0), entry.getIntOr("clearsDone",0),
                        PortNbt.contains(entry,"breakPlan", Tag.TAG_LONG) ? entry.getLongOr("breakPlan",0L) : -1,
                        PortNbt.contains(entry,"breakSpent", Tag.TAG_LONG) ? entry.getLongOr("breakSpent",0L) : -1,
                        entry.getLongOr("orderFee",0L), entry.getLongOr("orderFeeSpent",0L),
                        entry.getLongOr("speedExtra",0L), entry.getLongOr("speedSpent",0L), entry.getBooleanOr("fast",false), false);
                validate(row);
                if (!ids.add(row.id())) throw new IOException("Duplicate realty order ID");
                rows.add(row);
                var savedSpeeds = decodeSpeeds(PortNbt.longArray(entry,"speedReceipts"));
                if (!savedSpeeds.isEmpty()) archivedSpeeds.put(row.id(), savedSpeeds);
            }
            var history = new RealtyOrderHistory(file, owner, rows);
            history.speeds.putAll(archivedSpeeds);
            history.readAchievementTotals(tag);
            return history;
        } catch (RuntimeException corrupt) {
            throw new IOException("Cannot decode realty history", corrupt);
        }
    }

    RealtyBuild.Order find(UUID id) {
        for (var order : rows) if (id.equals(order.id())) return order;
        return null;
    }

    List<RealtyBuild.Order> recent() { return rows; }

    List<RealtyBuild.HistorySpeed> speedHistory(UUID order) { return speeds.getOrDefault(order, List.of()); }

    private static List<RealtyBuild.HistorySpeed> decodeSpeeds(long[] packed) {
        if (packed.length % 4 != 0 || packed.length > MAX_SPEED_RECEIPTS * 4) return List.of();
        var rows = new ArrayList<RealtyBuild.HistorySpeed>();
        var modes = RealtySpeed.values();
        for (int i = 0; i < packed.length; i += 4) {
            var id = new UUID(packed[i], packed[i+1]);
            long cents = packed[i+2], encoded = packed[i+3];
            if (id.version() != 3 || cents == 0 || cents == Long.MIN_VALUE || encoded < 0 || encoded > 0xffff)
                return List.of();
            int from = (int)encoded >> 8, to = (int)encoded & 255;
            if (from > modes.length || to > modes.length) return List.of();
            rows.add(new RealtyBuild.HistorySpeed(id, cents, from == 0 ? null : modes[from-1], to == 0 ? null : modes[to-1]));
        }
        return List.copyOf(rows);
    }

    private static long[] encodeSpeeds(List<RealtyBuild.HistorySpeed> rows) {
        var packed = new long[rows.size() * 4];
        int i = 0;
        for (var row : rows) {
            packed[i++] = row.receipt().getMostSignificantBits();
            packed[i++] = row.receipt().getLeastSignificantBits();
            packed[i++] = row.cents();
            packed[i++] = ((row.from() == null ? 0 : row.from().ordinal()+1) << 8)
                    | (row.to() == null ? 0 : row.to().ordinal()+1);
        }
        return packed;
    }

    private Path materialsFolder() { return file.getParent().resolve(owner + "-materials"); }

    private Path materialsFile(UUID order) { return materialsFolder().resolve(order + ".rmat"); }

    boolean hasMaterials(UUID id) {
        return find(id) != null && Files.isRegularFile(materialsFile(id), LinkOption.NOFOLLOW_LINKS);
    }

    RealtyOrderMaterials.Snapshot materials(UUID id) {
        var order = find(id);
        if (order == null || !Files.isRegularFile(materialsFile(id), LinkOption.NOFOLLOW_LINKS)) return null;
        try {
            var snapshot = RealtyOrderMaterials.read(materialsFile(id), owner, id);
            return snapshot.matches(order) ? snapshot : null;
        } catch (IOException unavailable) {
            LOG.debug("Cannot read optional realty material details for {}", id, unavailable);
            return null;
        }
    }

    void record(RealtyBuild.Order order) throws IOException { record(order, null); }

    void record(RealtyBuild.Order order, RealtyOrderMaterials.Snapshot snapshot) throws IOException {
        record(order, snapshot, List.of());
    }

    void record(RealtyBuild.Order order, RealtyOrderMaterials.Snapshot snapshot,
                List<RealtyBuild.HistorySpeed> adjustments) throws IOException {
        validate(order);
        var previous = find(order.id());
        if (previous != null) {
            if (!sameReceipt(previous,order)) throw new IOException("Realty order receipt differs from stored record");
            if (!hasMaterials(order.id())) saveMaterials(order, snapshot);
            if (!adjustments.isEmpty() && speedHistory(order.id()).isEmpty()) persist(rows, order.id(), adjustments);
            return;
        }
        // Save detail first. If receipt commit fails it remains unlisted, and a retry is safe.
        saveMaterials(order, snapshot);
        var updated = new ArrayList<RealtyBuild.Order>(Math.min(LIMIT, rows.size() + 1));
        updated.add(order);
        updated.addAll(rows.subList(0, Math.min(LIMIT - 1, rows.size())));
        boolean completed = countsForAchievement(order);
        persist(updated, order.id(), adjustments,completed&&completedCount<Long.MAX_VALUE?completedCount+1:completedCount,
                completed?completedSpent.add(java.math.BigInteger.valueOf(order.spent())):completedSpent);
        pruneMaterials();
    }

    /** Delete only a terminal history row. The ledger remains the authoritative replay guard. */
    boolean remove(UUID id) throws IOException {
        if (id == null || find(id) == null) return false;
        var updated = rows.stream().filter(row -> !id.equals(row.id())).toList();
        persist(updated, null, List.of());
        // The atomic history write is authoritative. An orphan is not visible and can be pruned later.
        try {
            var detail = materialsFile(id);
            if (Files.isDirectory(materialsFolder(), LinkOption.NOFOLLOW_LINKS) && Files.isRegularFile(detail, LinkOption.NOFOLLOW_LINKS)) Files.deleteIfExists(detail);
        } catch (IOException unavailable) {
            LOG.debug("Cannot remove unlisted realty material details for {}", id, unavailable);
        }
        return true;
    }

    private void persist(List<RealtyBuild.Order> updated, UUID withSpeed,
                         List<RealtyBuild.HistorySpeed> adjustments) throws IOException {
        persist(updated,withSpeed,adjustments,completedCount,completedSpent);
    }

    private void persist(List<RealtyBuild.Order> updated, UUID withSpeed,
                         List<RealtyBuild.HistorySpeed> adjustments,long nextCompleted,java.math.BigInteger nextSpent) throws IOException {
        var nextSpeeds = new java.util.HashMap<UUID, List<RealtyBuild.HistorySpeed>>();
        for (var row : updated) {
            var saved = row.id().equals(withSpeed) ? adjustments : speedHistory(row.id());
            if (!saved.isEmpty() && saved.size() <= MAX_SPEED_RECEIPTS) nextSpeeds.put(row.id(), List.copyOf(saved));
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt("version", 1);
        tag.putInt(POLICY_TAG, ACHIEVEMENT_POLICY);
        tag.putLong("achievementCompleted",nextCompleted);
        tag.putString("achievementSpent",nextSpent.toString());
        PortNbt.putUuid(tag,"owner", owner);
        ListTag items = new ListTag();
        for (var row : updated) {
            CompoundTag entry = new CompoundTag();
            PortNbt.putUuid(entry,"id", row.id());
            entry.putString("name", row.name());
            entry.putString("status", row.status());
            entry.putInt("placed", row.placed());
            entry.putInt("blocks", row.blocks());
            entry.putLong("charged", row.charged());
            entry.putLong("spent", row.spent());
            if (row.laborRate() > 0) entry.putLong("laborRate", row.laborRate());
            if (row.plannedReplacement() >= 0) {
                entry.putInt("clears", row.clears());
                entry.putInt("clearsDone", row.clearsDone());
                entry.putLong("breakPlan", row.plannedReplacement());
                entry.putLong("breakSpent", row.spentReplacement());
            }
            if (row.orderFee() != 0) {
                entry.putLong("orderFee", row.orderFee());
                entry.putLong("orderFeeSpent", row.orderFeeSpent());
            }
            if (row.fast()) entry.putBoolean("fast", true);
            if (row.speedExtra() != 0 || row.speedSpent()!=0) {
                entry.putLong("speedExtra", row.speedExtra());
                entry.putLong("speedSpent", row.speedSpent());
            }
            entry.putLong("refund", row.refund());
            entry.putLong("time", row.timeMs());
            if (nextSpeeds.containsKey(row.id())) entry.putLongArray("speedReceipts", encodeSpeeds(nextSpeeds.get(row.id())));
            items.add(entry);
        }
        tag.put("orders", items);
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "order-history-", ".tmp");
        try {
            NbtIo.writeCompressed(tag, temporary);
            try (var channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) { channel.force(true); }
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporary); }
        rows = List.copyOf(updated);
        completedCount=nextCompleted; completedSpent=nextSpent;
        speeds.clear();
        speeds.putAll(nextSpeeds);
    }

    private static boolean sameReceipt(RealtyBuild.Order a,RealtyBuild.Order b) {
        if(a.equals(b))return true;
        // A pre-upgrade terminal receipt had no persisted fast flag. It was display-only then;
        // tolerate that difference only when both orders have never bought an acceleration.
        if(a.speedExtra()!=0||b.speedExtra()!=0||a.speedSpent()!=0||b.speedSpent()!=0
                ||a.canAccelerate()||b.canAccelerate()||a.fast()==b.fast())return false;
        return a.equals(new RealtyBuild.Order(b.id(),b.name(),b.status(),b.placed(),b.blocks(),
                b.charged(),b.spent(),b.refund(),b.timeMs(),b.laborRate(),b.clears(),b.clearsDone(),
                b.plannedReplacement(),b.spentReplacement(),b.orderFee(),b.orderFeeSpent(),0,0,a.fast(),false));
    }

    private void saveMaterials(RealtyBuild.Order order, RealtyOrderMaterials.Snapshot snapshot) {
        if (snapshot == null) return;
        if (!snapshot.matches(order)) {
            LOG.warn("Cannot archive inconsistent material accounting for realty order {}", order.id());
            return;
        }
        try {
            RealtyOrderMaterials.write(materialsFile(order.id()), owner, order.id(), snapshot);
        } catch (IOException unavailable) {
            // Optional material details must not prevent completion or refunds.
            LOG.warn("Cannot archive optional material details for realty order {}", order.id(), unavailable);
        }
    }

    private void pruneMaterials() {
        var folder = materialsFolder();
        if (!Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS)) return;
        var keep = new HashSet<String>();
        for (var order : rows) keep.add(order.id() + ".rmat");
        try (var files = Files.newDirectoryStream(folder, "*.rmat")) {
            for (Path sidecar : files) {
                String name = sidecar.getFileName().toString();
                if (keep.contains(name) || !name.matches("[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.rmat")
                        || !Files.isRegularFile(sidecar, LinkOption.NOFOLLOW_LINKS)) continue;
                Files.deleteIfExists(sidecar);
            }
        } catch (IOException unavailable) {
            LOG.debug("Cannot prune old realty material details", unavailable);
        }
    }

    private static final long MAX_SPEED_ADJUSTMENT=15_000L*RealtyBuild.MAX_BLOCKS;
    private static void validate(RealtyBuild.Order row) throws IOException {
        boolean done = "completed".equals(row.status()) && row.placed() == row.blocks()
                && row.refund() == (row.plannedReplacement()>=0 ? row.plannedReplacement()-row.spentReplacement() : 0);
        boolean cancelled = ("cancelled".equals(row.status()) || "completed_partial".equals(row.status()))
                && row.placed() < row.blocks() && row.refund() > 0;
        if ((!done && !cancelled) || row.id() == null || row.name() == null || row.name().isBlank()
                || row.timeMs() <= 0 || row.blocks() <= 0 || row.blocks() > RealtyBuild.MAX_BLOCKS
                || row.placed() < 0 || row.charged() <= 0 || row.spent() < 0 || row.spent() > row.charged()
                || row.clears() < 0 || row.clears() > row.blocks() || row.clearsDone() < 0
                || row.clearsDone() > row.clears() || row.clearsDone() > row.placed()
                || row.placed() - row.clearsDone() > row.blocks() - row.clears()
                || (row.plannedReplacement() < 0 && (row.plannedReplacement() != -1
                    || row.spentReplacement() != -1 || row.clears() != 0))
                || (row.plannedReplacement() >= 0 && (row.spentReplacement() < 0 || row.spentReplacement() > row.spent()
                    || row.spentReplacement() > row.plannedReplacement() || row.plannedReplacement() > row.charged()
                    || row.plannedReplacement() - row.spentReplacement() > row.refund()))
                || row.orderFee() < 0 || (row.orderFeeSpent() != 0 && row.orderFeeSpent() != row.orderFee())
                || (row.orderFee() > 0 && row.blocks() == row.clears())
                || (row.orderFeeSpent() > 0 && row.placed() == row.clearsDone())
                || row.orderFeeSpent() > row.charged() - Math.max(0, row.plannedReplacement())
                || row.orderFeeSpent() > row.spent() - Math.max(0, row.spentReplacement())
                || row.speedExtra() < -MAX_SPEED_ADJUSTMENT || row.speedExtra() > MAX_SPEED_ADJUSTMENT
                || row.speedSpent() < -MAX_SPEED_ADJUSTMENT || row.speedSpent() > MAX_SPEED_ADJUSTMENT
                || ((row.speedExtra()!=0||row.speedSpent()!=0)&&(row.laborRate()<=0||row.blocks()==row.clears()))
                || (row.laborRate()>0&&(row.plannedLabor()<0||row.spentLabor()<0||row.spentLabor()>row.plannedLabor()))
                || row.speedExtra() > row.charged() - Math.max(0, row.plannedReplacement()) - row.orderFeeSpent()
                || row.speedSpent() > row.spent() - Math.max(0, row.spentReplacement()) - row.orderFeeSpent()
                || (row.speedSpent() != 0 && row.placed() == row.clearsDone())
                || row.speedExtra() - row.speedSpent() > row.refund()
                || (row.laborRate() != -1 && (row.laborRate() <= 0
                    || (row.blocks() > row.clears() && row.laborRate() >
                       (row.charged() - Math.max(0, row.plannedReplacement()) - row.orderFeeSpent() - row.speedExtra()) / (row.blocks() - row.clears()))
                    || (row.placed() > row.clearsDone() && row.laborRate() >
                       (row.spent() - Math.max(0, row.spentReplacement()) - row.orderFeeSpent() - row.speedSpent()) / (row.placed() - row.clearsDone()))))
                || row.refund() != row.charged() - row.spent() || (row.placed() == 0 && row.spent() != 0))
            throw new IOException("Invalid realty order receipt");
    }
}

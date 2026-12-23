package com.sss.cryptoeconomy.realty;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

/** Material-only accounting from the immutable placement plan, never the current shop price or the finished world. */
public final class RealtyOrderMaterials {
    private static final int MAGIC = 0x524D4154; // RMAT
    private static final int VERSION = 2;
    private static final int MAX_ROWS = 300_000;
    private static final int MAX_ID_BYTES = 4096;
    private static final long MAX_BYTES = 24L * 1024 * 1024;
    private static final int ROW_BYTES = Integer.BYTES * 3 + Long.BYTES * 2;
    private static final Comparator<Row> SPEND_ORDER = Comparator.comparingLong(Row::spentCents).reversed()
            .thenComparing(Comparator.comparingLong(Row::plannedCents).reversed())
            .thenComparing(Row::id);

    private RealtyOrderMaterials() {}

    public record Row(ResourceLocation id, int planned, int placed, long plannedCents, long spentCents) {
        public Row {
            Objects.requireNonNull(id, "Material ID");
            if (planned <= 0 || placed < 0 || placed > planned || plannedCents < 0 || spentCents < 0
                    || spentCents > plannedCents || (placed == 0 && spentCents != 0)
                    || (planned == placed && plannedCents != spentCents))
                throw new IllegalArgumentException("Invalid realty material totals");
        }

        public int remaining() { return planned - placed; }
        public long remainingCents() { return plannedCents - spentCents; }
    }

    /** Sorted by actual spending. An empty snapshot is valid for a clear-only order. Null is reserved for unknown data. */
    public record Snapshot(List<Row> rows, int flowPlanned, int flowPlaced) {
        public Snapshot(List<Row> rows){this(rows,0,0);}
        public Snapshot {
            rows=List.copyOf(rows);
            if(flowPlaced<0||flowPlanned<flowPlaced)throw new IllegalArgumentException("Invalid zero-material flow counts");
        }

        boolean matches(RealtyBuild.Order order) {
            if (order.laborRate() < 0) return false;
            try {
                // The authorization hold is not a debit. Only captured fee enters charged and spent.
                long expectedPlan = materialCents(order.charged(), order.plannedReplacement(),
                        order.plannedLabor(), order.orderFeeSpent());
                long expectedSpent = materialCents(order.spent(), order.spentReplacement(),
                        order.spentLabor(), order.orderFeeSpent());
                int planned = flowPlanned, placed = flowPlaced;
                long planCents = 0, spentCents = 0;
                for (Row row : rows) {
                    planned = Math.addExact(planned, row.planned());
                    placed = Math.addExact(placed, row.placed());
                    planCents = Math.addExact(planCents, row.plannedCents());
                    spentCents = Math.addExact(spentCents, row.spentCents());
                }
                return planned == order.blocks() - order.clears() && placed == order.placed() - order.clearsDone()
                        && planCents == expectedPlan && spentCents == expectedSpent;
            } catch (ArithmeticException corrupt) {
                return false;
            }
        }

        private static long materialCents(long total, long replacement, long labor, long capturedFee) {
            return Math.subtractExact(Math.subtractExact(Math.subtractExact(total,
                    Math.max(replacement, 0)), labor), capturedFee);
        }
    }

    /** One row per block ID; no per-position copy. Only a paid placement changes the accumulated prefix. */
    static final class Accumulator {
        private static final class Totals {
            int planned, placed, plannedUnits, placedUnits;
            long plannedCents, spentCents;
        }

        private final HashMap<ResourceLocation, Totals> counts = new HashMap<>();
        private Snapshot cached;
        private int flowPlanned,flowPlaced;

        void plan(BlockState after, long cost, long labor, long breakFee) {
            if (!after.isAir()) batch(after,cost,labor,breakFee,1,false);
        }

        void advance(BlockState after, long cost, long labor, long breakFee) {
            if (!after.isAir()) batch(after,cost,labor,breakFee,1,true);
        }

        // A frozen, dictionary-compressed plan can rebuild an entire type/prefix as one exact update.
        void batch(BlockState after, long cost, long labor, long breakFee, int n, boolean paid) {
            if(n<=0 || after.isAir()) throw new IllegalArgumentException("Invalid realty material group");
            int units = Math.multiplyExact(RealtyBlockMaterial.units(after),n);
            long cents = Math.multiplyExact(net(cost,labor,breakFee),n);
            // Do not fabricate a bucket for a flow. Historical frozen, nonzero material charges
            // remain visible on their original receipt and retain their exact amount.
            if(cents==0&&RealtyQuote.flowingLooseFluid(after)){
                if(paid){if(n>flowPlanned-flowPlaced)throw new IllegalArgumentException("Unplanned flow cells");
                    flowPlaced+=n;}else flowPlanned=Math.addExact(flowPlanned,n);
                cached=null;return;
            }
            var id = BuiltInRegistries.BLOCK.getKey(after.getBlock());
            if(paid) {
                var row=counts.get(id);
                if(row==null || n>row.planned-row.placed || units>row.plannedUnits-row.placedUnits || cents>row.plannedCents-row.spentCents)
                    throw new IllegalArgumentException("Unplanned material group");
                row.placed+=n; row.placedUnits+=units; row.spentCents+=cents;
            } else {
                var row=counts.computeIfAbsent(id,ignored->new Totals());
                row.planned=Math.addExact(row.planned,n); row.plannedUnits=Math.addExact(row.plannedUnits,units);
                row.plannedCents=Math.addExact(row.plannedCents,cents);
            }
            cached=null;
        }

        private static long net(long cost, long labor, long breakFee) {
            if (labor < 0 || breakFee < 0 || cost < breakFee || cost - breakFee < labor)
                throw new IllegalArgumentException("Invalid frozen realty step cost");
            // Labor and destruction do not appear in the material rows. Fluids and bundle remainders
            // stay with the block and exact cents that the original plan charged.
            return cost - breakFee - labor;
        }

        void plan(ResourceLocation id, long materialCents) {
            if (materialCents < 0) throw new IllegalArgumentException("Negative material charge");
            var row = counts.computeIfAbsent(Objects.requireNonNull(id), unused -> new Totals());
            row.plannedCents = Math.addExact(row.plannedCents, materialCents);
            row.planned++;
            row.plannedUnits++;
            cached = null;
        }

        void advance(ResourceLocation id, long materialCents) {
            var row = counts.get(id);
            if (row == null || row.placed >= row.planned || materialCents < 0
                    || materialCents > row.plannedCents - row.spentCents)
                throw new IllegalArgumentException("Unplanned material charge");
            row.placed++;
            row.placedUnits++;
            row.spentCents += materialCents;
            cached = null;
        }

        java.util.Set<ResourceLocation> blockIds(){return java.util.Collections.unmodifiableSet(counts.keySet());}

        int remaining(ResourceLocation id) {
            var row = counts.get(id);
            return row == null ? 0 : row.planned - row.placed;
        }

        int remainingUnits(ResourceLocation id) {
            var row=counts.get(id);
            return row==null ? 0 : row.plannedUnits-row.placedUnits;
        }

        int plannedUnits(ResourceLocation id) {
            var row=counts.get(id);
            return row==null ? 0 : row.plannedUnits;
        }

        boolean multiUnit(ResourceLocation id) {
            var row=counts.get(id);
            return row!=null && row.plannedUnits>row.planned;
        }

        Snapshot snapshot() {
            if (cached != null) return cached;
            var rows = new ArrayList<Row>(counts.size());
            counts.forEach((id, totals) -> rows.add(new Row(id, totals.planned, totals.placed,
                    totals.plannedCents, totals.spentCents)));
            rows.sort(SPEND_ORDER);
            cached = new Snapshot(rows,flowPlanned,flowPlaced);
            return cached;
        }
    }

    /** Separate sidecar: damage or oversized optional details cannot invalidate existing financial receipts. */
    static void write(Path file, UUID owner, UUID order, Snapshot snapshot) throws IOException {
        if (snapshot.rows().size() > MAX_ROWS) throw new IOException("Too many realty material rows");
        Files.createDirectories(file.getParent());
        Path temporary = Files.createTempFile(file.getParent(), "order-materials-", ".tmp");
        try {
            try (var out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(temporary)))) {
                out.writeInt(MAGIC);
                out.writeInt(VERSION);
                writeUuid(out, owner);
                writeUuid(out, order);
                out.writeInt(snapshot.rows().size());
                out.writeInt(snapshot.flowPlanned());out.writeInt(snapshot.flowPlaced());
                long bytes = Integer.BYTES * 5 + Long.BYTES * 4;
                for (Row row : snapshot.rows()) {
                    byte[] id = row.id().toString().getBytes(StandardCharsets.UTF_8);
                    if (id.length == 0 || id.length > MAX_ID_BYTES || (bytes += id.length + ROW_BYTES) > MAX_BYTES)
                        throw new IOException("Realty material archive exceeds its size limit");
                    out.writeInt(id.length);
                    out.write(id);
                    out.writeInt(row.planned());
                    out.writeInt(row.placed());
                    out.writeLong(row.plannedCents());
                    out.writeLong(row.spentCents());
                }
            }
            if (Files.size(temporary) > MAX_BYTES) throw new IOException("Realty material archive exceeds its size limit");
            try (var channel = FileChannel.open(temporary, StandardOpenOption.WRITE)) { channel.force(true); }
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(temporary); }
    }

    static Snapshot read(Path file, UUID owner, UUID order) throws IOException {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > MAX_BYTES)
            throw new IOException("Invalid realty material archive");
        try (var in = new DataInputStream(new GZIPInputStream(Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)))) {
            if(in.readInt()!=MAGIC)throw new IOException("Invalid realty material archive");
            int version=in.readInt();
            if ((version!=1 && version!=VERSION) || !owner.equals(readUuid(in)) || !order.equals(readUuid(in)))
                throw new IOException("Invalid realty material archive header");
            int count = in.readInt();
            if (count < 0 || count > MAX_ROWS) throw new IOException("Invalid realty material row count");
            int flowPlanned=version>=2?in.readInt():0,flowPlaced=version>=2?in.readInt():0;
            var rows = new ArrayList<Row>(count);
            var ids = new HashSet<ResourceLocation>();
            long bytes = Integer.BYTES * (version>=2?5:3) + Long.BYTES * 4;
            for (int i = 0; i < count; i++) {
                int length = in.readInt();
                if (length <= 0 || length > MAX_ID_BYTES || (bytes += length + ROW_BYTES) > MAX_BYTES)
                    throw new IOException("Invalid realty material ID length");
                byte[] idBytes = new byte[length];
                in.readFully(idBytes);
                String encoded = new String(idBytes, StandardCharsets.UTF_8);
                var id = ResourceLocation.tryParse(encoded);
                if (id == null || !id.toString().equals(encoded) || !ids.add(id))
                    throw new IOException("Invalid or duplicate realty material ID");
                rows.add(new Row(id, in.readInt(), in.readInt(), in.readLong(), in.readLong()));
            }
            if (in.read() != -1) throw new IOException("Unexpected realty material archive data");
            rows.sort(SPEND_ORDER);
            return new Snapshot(rows,flowPlanned,flowPlaced);
        } catch (IllegalArgumentException corrupt) {
            throw new IOException("Invalid realty material archive contents", corrupt);
        }
    }

    private static void writeUuid(DataOutputStream out, UUID id) throws IOException {
        out.writeLong(id.getMostSignificantBits());
        out.writeLong(id.getLeastSignificantBits());
    }

    private static UUID readUuid(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }
}

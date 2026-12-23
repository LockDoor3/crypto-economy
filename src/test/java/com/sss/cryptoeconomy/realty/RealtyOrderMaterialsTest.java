package com.sss.cryptoeconomy.realty;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;

/** Frozen accounting, mixed placement/clear receipts, and optional detail archive on an isolated fixture. */
public final class RealtyOrderMaterialsTest {
    private static final ResourceLocation STONE = ResourceLocation.parse("minecraft:stone");
    private static final ResourceLocation PLANKS = ResourceLocation.parse("minecraft:oak_planks");
    private static final ResourceLocation LADDER = ResourceLocation.parse("minecraft:ladder");
    private static final UUID OWNER = UUID.fromString("65bb2b54-50c5-432a-abd0-b2a71c897509");
    private static final UUID ORDER = UUID.fromString("12345678-9abc-4def-9123-456789abcdef");

    public static void main(String[] args) throws Exception {
        PortRealtyBootstrap.prepare();
        SharedConstants.tryDetectVersion();
        var bootstrapped = Bootstrap.class.getDeclaredField("isBootstrapped");
        bootstrapped.setAccessible(true);
        bootstrapped.setBoolean(null, true);
        BuiltInRegistries.bootStrap();
        var dir = Files.createTempDirectory("realty-materials-test-");
        try {
            var partial = partialReceipt();
            roundTripAndCorruption(dir, partial);
            removeOnlySelected(dir.resolve("removal"), partial);
            retention(dir.resolve("retention"), partial);
            clearOnlyAndLegacy(dir.resolve("legacy"));
            cancelBeforeFirstPlacement(dir.resolve("released-hold"));
            largePlan();
        } finally {
            // The test only reads/deletes its own freshly created fixture directory.
            try (var files = Files.walk(dir)) {
                for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
        System.out.println("Realty materials: frozen cents, bundle distribution, fee/clear exclusions, exact partial rows, "
                + "retention, legacy absence, corruption isolation and 300k-column aggregation passed.");
    }

    private static RealtyOrderMaterials.Snapshot partialReceipt() {
        var a = new RealtyOrderMaterials.Accumulator();
        // Uneven bundle share: 11 cent package of two left a 6-cent cell and a 5-cent cell.
        a.plan(Blocks.STONE.defaultBlockState(), 150 + 6 + 10, 150, 10);
        a.plan(Blocks.STONE.defaultBlockState(), 150 + 5, 150, 0);
        a.plan(Blocks.OAK_PLANKS.defaultBlockState(), 150 + 32, 150, 0);
        a.plan(Blocks.LADDER.defaultBlockState(), 150, 150, 0);
        a.plan(Blocks.AIR.defaultBlockState(), 10, 150, 10);
        check(a.snapshot().rows().get(0).id().equals(PLANKS), "planned spend breaks a tie before work begins");
        a.advance(Blocks.AIR.defaultBlockState(), 10, 150, 10);
        a.advance(Blocks.STONE.defaultBlockState(), 150 + 6 + 10, 150, 10);
        var snapshot = a.snapshot();
        check(snapshot == a.snapshot(), "same booked progress reuses snapshot");
        check(snapshot.rows().size() == 3, "clear contributes no material row");
        check(snapshot.rows().get(0).equals(new RealtyOrderMaterials.Row(STONE, 2, 1, 11, 6)),
                "actual cost is first, dollar overhead not classified as stone");
        check(snapshot.rows().get(0).remaining() == 1 && snapshot.rows().get(0).remainingCents() == 5,
                "partial package preserves exact per-step remainder");
        check(snapshot.rows().get(1).id().equals(PLANKS) && snapshot.rows().get(2).id().equals(LADDER),
                "not-yet-spent rows include zero-cost materials");
        check(snapshot.matches(partialOrder(1_000)), "material spend agrees with receipt minus clear, labor and fee");
        check(!snapshot.matches(partialOrder(999)), "fee must not leak into material cost");
        a.advance(Blocks.STONE.defaultBlockState(), 150 + 5, 150, 0);
        check(a.snapshot().rows().get(0).placed() == 2 && snapshot.rows().get(0).placed() == 1,
                "previous immutable snapshot unaffected by later progress");
        return snapshot;
    }

    private static RealtyBuild.Order partialOrder(long fee) {
        // One demolition, one completed replacement, three pending placements.
        return new RealtyBuild.Order(ORDER, "Fixture", "cancelled", 2, 5, 1663, 1176, 487, 1, 150,
                1, 1, 20, 20, fee, fee);
    }

    private static void roundTripAndCorruption(Path dir, RealtyOrderMaterials.Snapshot snapshot) throws Exception {
        var history = RealtyOrderHistory.open(dir, OWNER);
        check(!history.hasMaterials(ORDER) && history.materials(ORDER) == null, "unlisted detail is not exposed");
        history.record(partialOrder(1_000), snapshot);
        var loaded = RealtyOrderHistory.open(dir, OWNER);
        check(partialOrder(1_000).equals(loaded.find(ORDER)), "fee and totals survive reopening");
        check(loaded.hasMaterials(ORDER) && snapshot.equals(loaded.materials(ORDER)), "partial detail round trip");
        var path = dir.resolve(OWNER + "-materials").resolve(ORDER + ".rmat");
        try {
            RealtyOrderMaterials.read(path, ORDER, OWNER);
            throw new AssertionError("Wrong identity accepted");
        } catch (IOException expected) {}
        Files.writeString(path, "broken");
        check(loaded.materials(ORDER) == null && loaded.find(ORDER) != null, "optional damage never hides receipt");
    }

    private static void removeOnlySelected(Path dir, RealtyOrderMaterials.Snapshot snapshot) throws Exception {
        var history = RealtyOrderHistory.open(dir, OWNER);
        history.record(partialOrder(1_000), snapshot);
        var keep = new RealtyBuild.Order(new UUID(0, 7), "Keep", "completed", 1, 1, 100, 100, 0, 2, 100,
                0, 0, -1, -1, 0, 0);
        history.record(keep);
        var otherOwner = new UUID(0, 42);
        var otherHistory = RealtyOrderHistory.open(dir, otherOwner);
        otherHistory.record(partialOrder(1_000), snapshot);
        var selectedFile = dir.resolve(OWNER + "-materials").resolve(ORDER + ".rmat");
        var otherFile = dir.resolve(otherOwner + "-materials").resolve(ORDER + ".rmat");
        var unrelatedFile = dir.resolve("unrelated.dat");
        Files.writeString(unrelatedFile, "unchanged");
        check(Files.isRegularFile(selectedFile) && Files.isRegularFile(otherFile), "fixture archives exist");
        check(history.remove(ORDER) && !history.remove(ORDER), "delete succeeds once");
        check(!history.hasMaterials(ORDER) && !Files.exists(selectedFile), "only deleted order's detail is removed");
        check(RealtyOrderHistory.open(dir, OWNER).recent().equals(java.util.List.of(keep)), "only selected receipt is deleted across reopen");
        check(RealtyOrderHistory.open(dir, otherOwner).find(ORDER).equals(partialOrder(1_000))
                && Files.isRegularFile(otherFile), "different owner's receipt and detail are untouched");
        check(Files.readString(unrelatedFile).equals("unchanged"), "other files are untouched");
    }

    private static void retention(Path dir, RealtyOrderMaterials.Snapshot oldest) throws Exception {
        var history = RealtyOrderHistory.open(dir, OWNER);
        history.record(partialOrder(1_000), oldest);
        for (int i = 1; i <= 200; i++) {
            var id = new UUID(0, i);
            // Old receipts intentionally carry no per-material detail. Receipt shape has no up-front fee.
            history.record(new RealtyBuild.Order(id, "Legacy", "completed", 1, 1, 100, 100, 0, i, 100,
                    0, 0, -1, -1, 0, 0));
        }
        check(history.recent().size() == 200 && history.find(ORDER) == null, "retention of financial receipts unchanged");
        check(!Files.exists(dir.resolve(OWNER + "-materials").resolve(ORDER + ".rmat")), "evicted details are pruned");
        check(RealtyOrderHistory.open(dir, OWNER).recent().size() == 200, "reopen full retained history");
    }

    private static void clearOnlyAndLegacy(Path dir) throws Exception {
        var history = RealtyOrderHistory.open(dir, OWNER);
        var clear = new RealtyBuild.Order(ORDER, "Clear", "completed", 2, 2, 20, 20, 0, 1, 150,
                2, 2, 20, 20, 0, 0);
        var empty = new RealtyOrderMaterials.Accumulator().snapshot();
        check(empty.matches(clear), "empty material rows match a clear-only result");
        history.record(clear, empty);
        check(history.materials(ORDER).rows().isEmpty(), "known empty is distinct from unknown");
        var legacy = new UUID(0, 201);
        history.record(new RealtyBuild.Order(legacy, "Legacy", "completed", 1, 1, 100, 100, 0, 2, -1,
                0, 0, -1, -1, 0, 0));
        check(!history.hasMaterials(legacy) && history.materials(legacy) == null, "no invented details for v1 receipt");
        var restored = RealtyOrderHistory.open(dir, OWNER);
        check(restored.find(legacy).orderFee() == 0 && restored.find(legacy).orderFeeSpent() == 0,
                "pre-fee receipts default to zero");
    }

    private static void cancelBeforeFirstPlacement(Path dir) throws Exception {
        var a = new RealtyOrderMaterials.Accumulator();
        a.plan(STONE, 45);
        var order = new RealtyBuild.Order(ORDER, "Cancelled during clearing", "cancelled", 1, 2,
                205, 10, 195, 1, 150, 1, 1, 10, 10, 1_000, 0);
        // Releasing the authorization does not increase debit, refund or material spend.
        check(a.snapshot().matches(order), "uncaptured fee is not deducted from construction charges");
        var history = RealtyOrderHistory.open(dir, OWNER);
        history.record(order, a.snapshot());
        check(RealtyOrderHistory.open(dir, OWNER).materials(ORDER).equals(a.snapshot()), "full fee hold release survived receipt validation");
    }

    private static void largePlan() {
        var a = new RealtyOrderMaterials.Accumulator();
        for (int i = 0; i < 300_000; i++) a.plan(STONE, 2);
        for (int i = 0; i < 200_000; i++) a.advance(STONE, 2);
        check(a.snapshot().rows().equals(java.util.List.of(new RealtyOrderMaterials.Row(STONE, 300_000, 200_000,
                600_000, 400_000))), "aggregation stays one row, not one row per cell");
    }

    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}

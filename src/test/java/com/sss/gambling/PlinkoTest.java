package com.sss.gambling;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.Random;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;

final class PlinkoTest {
    public static void main(String[] args) {
        verifySettlement();
        System.out.println("Plinko settlement, reload and queue cleanup verified");
    }

    static void verify() {
        for (int rows = 8; rows <= 16; rows++) {
            int[] frequencies = new int[rows + 1];
            for (int path = 0; path < 1 << rows; path++) frequencies[PlinkoRules.slot(path)]++;
            int binomial = 1;
            for (int slot = 0; slot <= rows; slot++) {
                require(frequencies[slot] == binomial, "Trajectories reach each binomial slot");
                binomial = binomial * (rows - slot) / (slot + 1);
            }
            double priorVariance = 0;
            for (int difficulty = 0; difficulty < 4; difficulty++) {
                int[] table = PlinkoRules.table(rows, difficulty);
                long numerator = 0, squares = 0;
                for (int slot = 0; slot <= rows; slot++) {
                    int units = table[slot];
                    require(units >= 1 && units == table[rows - slot], "Positive symmetric tenths");
                    require(slot == 0 || slot > rows / 2 || units <= table[slot - 1], "Payout rises toward edges");
                    numerator += frequencies[slot] * (long) units;
                    squares += frequencies[slot] * (long) units * units;
                }
                double expected = (double) numerator / (10L << rows);
                double variance = (double) squares / (100L << rows) - expected * expected;
                require(Math.abs(expected - .99) <= .0002, "All 36 theoretical returns within 0.02 percentage points");
                require(variance > priorVariance, "Volatility rises with difficulty");
                priorVariance = variance;
                require(rows != 16 || table[0] == new int[]{160, 1100, 10000, 100000}[difficulty], "16-row maxima");
                verifyLimits(rows, difficulty, table[0]);
            }
        }
        verifySettlement();
        verifyInterfaceGeometry();
        System.out.println("Plinko passed 36 RTP, volatility, and payout limit checks, all paths, and persisted settlements");
    }

    private static void verifyInterfaceGeometry() {
        for (int width : new int[]{320, 409, 682, 1024, 1920}) {
            for (boolean fullscreen : new boolean[]{false, true}) {
                var layout = GamblingLayout.target(width, Math.max(228, width / 2), fullscreen);
                int content = Math.max(GamblingLayout.MIN_CONTENT_WIDTH, layout.width());
                int board = content - layout.sidebar() - layout.controls() - 89;
                var bounds = new GamblingCards.Box(13, 30, Math.max(20, board), Math.max(66, layout.height() - 70));
                for (int rows = 8; rows <= 16; rows++) {
                    int room = Math.max(1, (bounds.w() - 12) / (rows + 1) - 3);
                    for (int difficulty = 0; difficulty < 4; difficulty++) {
                        int widest = 0;
                        for (int slot = 0; slot <= rows; slot++) {
                            int ink = PlinkoView.cellFill(difficulty, rows, slot, 1);
                            require(1.05 / (luminance(ink) + .05) >= 4.5, "White labels stay legible on a lit tile");
                            widest = Math.max(widest, PlinkoView.label(PlinkoRules.units(rows, difficulty, slot)).length() * 6);
                        }
                        for (int guiScale = 1; guiScale <= 4; guiScale++) {
                            float scale = PlinkoView.labelScale(room, widest, guiScale);
                            require(scale > 0 && scale <= 1 && scale * widest <= room + .0001, "Shared label size fits the widest value");
                            if (room * guiScale >= widest && scale < 1)
                                require(Math.abs(scale * guiScale - Math.round(scale * guiScale)) < .0001, "Fit snaps to physical pixels");
                        }
                    }
                }
                for (int x : new int[]{bounds.x() + 2, bounds.center(), bounds.x() + bounds.w() - 2}) {
                    int tipWidth = Math.min(120, bounds.w() - 4);
                    var high = PlinkoView.tipBounds(bounds, x, bounds.y() + 7, bounds.y() + 10, tipWidth, 39);
                    var low = PlinkoView.tipBounds(bounds, x, bounds.y() + bounds.h() - 7, bounds.y() + bounds.h() - 4, tipWidth, 39);
                    for (var tip : new GamblingCards.Box[]{high, low}) {
                        require(bounds.contains(tip.x(), tip.y()) && bounds.contains(tip.x() + tip.w() - 1, tip.y() + tip.h() - 1),
                                "Tooltip fits the visible interface at either edge");
                    }
                    require(high.y() > bounds.y() + 10 && low.y() + low.h() < bounds.y() + bounds.h() - 7,
                            "Switch below the anchor at the top and above at the bottom");
                }
            }
        }
        System.out.println("Plinko UI verified shared label size, label contrast and anchored tooltip bounds");
    }

    private static double luminance(int color) {
        return .2126 * linear(color >> 16 & 255) + .7152 * linear(color >> 8 & 255) + .0722 * linear(color & 255);
    }

    private static double linear(int value) {
        double srgb = value / 255.0;
        return srgb <= .04045 ? srgb / 12.92 : Math.pow((srgb + .055) / 1.055, 2.4);
    }

    private static void verifyLimits(int rows, int difficulty, int edge) {
        BigInteger rich = BigInteger.valueOf(Long.MAX_VALUE).shiftLeft(8);
        for (boolean mass : new boolean[]{false, true}) {
            int costFactor = mass ? 99 : 1, count = mass ? 100 : 1;
            long max = PlinkoRules.maximumStake(0, rich, rows, difficulty, mass);
            long payout = Math.multiplyExact(PlinkoRules.payout(max, edge), count);
            require(payout > 0 && PlinkoRules.cost(max, mass) > 0, "Worst case fits a signed long");
            require(PlinkoRules.maximumStake(1_000_000_000, rich, rows, difficulty, mass) == 1_000_000_000L / costFactor, "Global cap");
            require(PlinkoRules.maximumStake(0, BigInteger.valueOf(9999), rows, difficulty, mass) == 9999 / costFactor, "Balance cap");
        }
    }

    private static void verifySettlement() {
        var player = new CompoundTag();
        for (int i=0;i<100_000;i++) require(PlinkoState.playing(player)==null && player.isEmpty(), "idle probe cannot create state");
        var state = PlinkoState.data(player);
        require(PlinkoState.playing(player)==null && !state.contains("active"), "idle probe cannot create a queue");
        state.putString("active","invalid");
        require(PlinkoState.playing(player)==null, "wrong list type remains idle");
        var rng = new Random(7);
        long now = 100_000, stake = 333;
        var mass = PlinkoState.create(now, stake, 16, 3, true, rng);
        require(mass.getLongOr("cost", 0L) == 99 * stake && com.sss.cryptoeconomy.PortNbt.intArray(mass,"paths").length == 100, "Mass cost and count");
        var graph = PlinkoView.Distribution.from(reload(mass));
        require(Arrays.stream(graph.hits()).sum() == 100 && Arrays.stream(graph.paidBySlot()).sum() == mass.getLongOr("payout", 0L),
                "Graph accounts for all paid balls and per-ball rounding from the saved round");
        for (int slot = 0; slot < graph.hits().length; slot++) {
            long paidPerBall = PlinkoRules.payout(stake, PlinkoRules.units(16, 3, slot));
            require(graph.paidBySlot()[slot] == graph.hits()[slot] * paidPerBall, "Each bar sums the correct saved payouts");
        }
        require(mass.getLongOr("payout", 0L) == Arrays.stream(com.sss.cryptoeconomy.PortNbt.intArray(mass,"paths"))
                .mapToLong(path -> PlinkoRules.payout(stake, PlinkoRules.units(16, 3, PlinkoRules.slot(path)))).sum(), "Mass pays sum of rounded balls");
        require(PlinkoState.canStart(state, now, stake, 16, 3, true), "Allow first mass round");
        PlinkoState.start(state, mass);
        require(PlinkoState.playing(player)==state, "pending mass round is visible to the tick");
        require(!PlinkoState.canStart(state, now + 250, stake, 16, 3, false), "Mass is exclusive");
        require(!PlinkoState.hasDueRound(state, PlinkoState.ends(mass) - 1) && PlinkoState.hasDueRound(state, PlinkoState.ends(mass)),
                "Only the due tick needs to stage the saved state and check wallet receipts");
        require(!PlinkoState.settle(state, PlinkoState.ends(mass) - 1, round -> { throw new AssertionError("Premature settlement"); }), "All mass balls land before payout");
        var loaded = reload(state);
        long[] credited = {0, 0};
        require(PlinkoState.settle(loaded, PlinkoState.ends(mass), round -> {
            credited[0] += round.getLongOr("payout", 0L);
            credited[1]++;
        }), "Settle an already paid mass purchase after restart");
        require(credited[0] == mass.getLongOr("payout", 0L) && credited[1] == 1 && PlinkoState.history(loaded).size() == 1, "Exactly one payout and history item");
        require(!PlinkoState.settle(reload(loaded), Long.MAX_VALUE, round -> { throw new AssertionError("Duplicate settlement"); }), "Reload cannot pay twice");
        require(loaded.getCompoundOrEmpty("stats").getLongOr("balls", 0L) == 100 && loaded.getCompoundOrEmpty("stats").getLongOr("bestCost", 0L) == 99 * stake,
                "Record ball count and actual cost");

        require(!PlinkoState.hasDueRound(loaded, Long.MAX_VALUE), "Finished mass round is no longer scheduled");
        var recovered = reload(loaded);
        PlinkoState.start(recovered, mass.copy());
        require(PlinkoState.settle(recovered, PlinkoState.ends(mass), round -> { throw new AssertionError("Already recorded round credited again"); }),
                "Queue cleanup is a state change even when history already contains the result");
        require(PlinkoState.active(recovered).isEmpty() && PlinkoState.history(recovered).size() == 1,
                "Persist cleanup without changing history or totals");

        state = new CompoundTag();
        for (int i = 0; i < 30; i++) {
            long time = now + i * 200;
            require(PlinkoState.canStart(state, time, stake, 8, 0, false), "Accept the next legal single drop");
            PlinkoState.start(state, PlinkoState.create(time, stake, 8, 0, false, rng));
            require(!PlinkoState.canStart(state, time + 199, stake, 8, 0, false), "Enforce 200 ms");
            require(!PlinkoState.canStart(state, time + 200, stake + 1, 8, 0, false)
                    && !PlinkoState.canStart(state, time + 200, stake, 9, 0, false)
                    && !PlinkoState.canStart(state, time + 200, stake, 8, 1, false), "Pin paid settings");
        }
        require(!PlinkoState.canStart(state, now + 6000, stake, 8, 0, false), "Reject 31st active ball");
        int[] callbacks = {0};
        PlinkoState.settle(reload(state), Long.MAX_VALUE, round -> callbacks[0]++);
        require(callbacks[0] == 30, "Settle all independent prepaid single drops");
        require(PlinkoRules.intensity(499, 10) == 0 && PlinkoRules.intensity(500, 10) == 1
                && PlinkoRules.intensity(2000, 10) == 2 && PlinkoRules.intensity(10000, 10) == 3, "Big Win thresholds");
        var disabled = new GamblingNetwork.Limits(9500, 100, 1_000_000_000, 5000, 127);
        require(!GamblingServer.allowsRequest(disabled, GamblingNetwork.PLINKO_DROP)
                && !GamblingServer.allowsRequest(disabled, GamblingNetwork.PLINKO_MASS), "Disable both paid actions");
    }

    private static CompoundTag reload(CompoundTag state) {
        try {
            var bytes = new ByteArrayOutputStream();
            NbtIo.writeCompressed(state, bytes);
            return NbtIo.readCompressed(new ByteArrayInputStream(bytes.toByteArray()), net.minecraft.nbt.NbtAccounter.create(16 * 1024 * 1024));
        } catch (IOException e) {
            throw new AssertionError("Cannot round-trip paid Plinko state", e);
        }
    }

    private static void require(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
    }
}

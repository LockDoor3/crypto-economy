package com.sss.gambling;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.SplittableRandom;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

import static com.sss.gambling.LotteryRules.*;

public final class LotteryTest {
    private static final UUID OWNER = new UUID(3, 5), ID = new UUID(9, 11);
    private static final long PRICE = 1_003;

    public static void main(String[] args) throws IOException {
        lucky();
        treasure();
        persistenceAndSettlement();
        verifyGeneratedBoards();
        verifyScratchAndLegacy();
        verifyLayout();
        verifyRequestCodec();
        System.out.println("Lottery verified: exact payouts, natural maxima, masked selection, restart recovery, single debit and credit.");
    }

    private static void lucky() {
        int copper = Symbol.COPPER.ordinal(), star = Symbol.STAR.ordinal();
        int[] sample = {copper, copper, copper, 2, 3, -1};
        check(evaluate(Type.LUCKY, sample, ALL_LUCKY, 0).units() == 200, "3 copper, neutral bonus");
        check(evaluate(Type.LUCKY, sample, ALL_LUCKY, 200).units() == 400, "half times two");
        check(evaluate(Type.LUCKY, sample, ALL_LUCKY, 150).payout(PRICE) == 752, "0.75x rounded at final EMC credit");
        sample[3] = copper;
        check(evaluate(Type.LUCKY, sample, ALL_LUCKY, 0).units() == 400, "4 copper");
        sample[4] = copper;
        check(evaluate(Type.LUCKY, sample, ALL_LUCKY, 0).units() == 600, "5 copper");
        Arrays.fill(sample, 0, 5, star);
        var max = evaluate(Type.LUCKY, sample, ALL_LUCKY, 1000);
        check(max.max(Type.LUCKY) && max.units() == 1500 * UNITS, "Lucky natural maximum");
        long high = Long.MAX_VALUE / 1500;
        check(max.payout(high) == high * 1500 && canRepresentPayout(Type.LUCKY, high)
            && !canRepresentPayout(Type.LUCKY, high + 1), "Maximum long payout fits");
        Arrays.fill(sample, 0, 5, Symbol.COAL.ordinal());
        check(evaluate(Type.LUCKY, sample, ALL_LUCKY, 1000).units() == 0, "Coal pays zero");
        sample = new int[] {0, 1, 0, 2, 3, -1};
        check(evaluate(Type.LUCKY, sample, ALL_LUCKY, 1000).units() == 0, "No match stays zero");
    }

    private static void treasure() {
        int star = Symbol.STAR.ordinal(), heart = Symbol.HEART.ordinal(), tnt = Symbol.TNT.ordinal();
        int g = Symbol.GOLD.ordinal(), n = Symbol.NETHERITE.ordinal();
        int[] sample = {star, star, n, n, heart, tnt, tnt, 0, 0, 0, 0, 0, 0, 0, 0};
        check(evaluate(Type.TREASURE, sample, 31, 1000).max(Type.TREASURE), "Treasure natural max, hidden TNT ignored");
        for (int bonus : HEART_FACTORS) {
            check(evaluate(Type.TREASURE, sample, 31, bonus * 100).units() == 120 * UNITS * bonus, "Heart factor");
        }
        sample = new int[]{star, Symbol.EMERALD.ordinal(), Symbol.DIAMOND.ordinal(), heart, tnt, tnt, g, 0, 0, 0, 0, 0, 0, 0, 0};
        check(evaluate(Type.TREASURE, sample, 31, 1000).units() == 285 * UNITS, "57x times ten and half");
        check(evaluate(Type.TREASURE, sample, 0x37, 1000).units() == 57 * UNITS / 4, "Two TNT retain a quarter");
        int[] otherOrder = {tnt, heart, Symbol.DIAMOND.ordinal(), Symbol.EMERALD.ordinal(), star};
        check(evaluate(Type.TREASURE, otherOrder, 31, 1000).units() == 285 * UNITS, "Order independent");
        int[] fraction = {g, tnt, tnt, 0, 0};
        check(evaluate(Type.TREASURE, fraction, 31, 0).payout(PRICE) == 376, "3/8x keeps fractional EMC until settlement");
        int[] zero = {heart, 0, 0, tnt, 0};
        check(evaluate(Type.TREASURE, zero, 31, 1000).units() == 0, "Heart and TNT with no treasure");
    }

    private static void persistenceAndSettlement() throws IOException {
        var random = new SplittableRandom(184744);
        CompoundTag lucky = LotteryState.newTicket(OWNER, ID, Type.LUCKY, PRICE, random);
        check(!LotteryState.scratch(lucky, 5, LotteryScratch.full(true)), "Bonus locked until all five cells");
        for (int i = 0; i < 5; i++) check(LotteryState.scratch(lucky, i, LotteryScratch.full(true)), "Lucky base reveal");
        check(LotteryState.scratch(lucky, 5, LotteryScratch.full(true)) && LotteryState.finish(lucky, 1), "Bonus settles Lucky");
        check(!LotteryState.finish(lucky, 2), "Cannot finish twice");

        CompoundTag player = new CompoundTag();
        CompoundTag ledger = LotteryState.data(player);
        CompoundTag initial = LotteryState.newTicket(OWNER, ID, Type.TREASURE, PRICE, random);
        int[] board = {Symbol.GOLD.ordinal(), Symbol.GOLD.ordinal(), Symbol.TNT.ordinal(), 0, 0, 0, 0,
            Symbol.HEART.ordinal(), 0, 0, 0, 0, 0, 0, 0};
        initial.putIntArray("cells", board);
        initial.putInt("bonus", 1000);
        Account account = new Account(5_000);
        rejectPurchase(ledger, initial, BigInteger.valueOf(PRICE - 1));
        LotteryState.prepare(ledger, initial, account.balance(), false);
        ledger = LotteryState.data(reload(player));
        check(LotteryState.recover(ledger, OWNER, account), "Recover purchase before debit");
        check(account.balance().longValueExact() == 3997, "Cost debited exactly once");
        check(LotteryState.recover(ledger, OWNER, account) && account.balance().longValueExact() == 3997, "Duplicate recovery does nothing");

        rejectPurchase(ledger, LotteryState.newTicket(OWNER, new UUID(33, 99), Type.LUCKY, PRICE, random), account.balance());
        CompoundTag active = LotteryState.active(ledger);
        check(!LotteryState.belongs(active, new UUID(1, 1), ID) && !LotteryState.belongs(active, OWNER, new UUID(1, 1)),
            "Owner and ticket ID both required");
        check(LotteryState.belongs(active, OWNER, ID), "Active owner can resume");
        check(!LotteryState.scratch(active, -1, tinyStroke()) && !LotteryState.scratch(active, 15, tinyStroke()), "Reject out-of-range cells");
        check(!LotteryState.scratch(active, 0, new LotteryScratch()), "Empty stroke does not reserve a choice");
        for (int i : new int[]{4, 1, 2, 3, 0}) check(LotteryState.scratch(active, i, tinyStroke()), "First touch reserves that cell");
        check(!LotteryState.scratch(active, 4, tinyStroke()), "Repeated samples do not increase scratched area");
        check(!LotteryState.scratch(active, 5, LotteryScratch.full(false)), "Sixth cell rejected even with all other cells partial");
        CompoundTag view = LotteryState.snapshot(ledger).getCompoundOrEmpty("active");
        check(!view.contains("owner") && !view.contains("bonus") && com.sss.cryptoeconomy.PortNbt.intArray(view,"cells")[7] == -1, "No hidden contents or owner in snapshot");
        check(com.sss.cryptoeconomy.PortNbt.intArray(view,"cells")[1] == Symbol.GOLD.ordinal(), "Confirmed selection can be shown");
        check(com.sss.cryptoeconomy.PortNbt.intArray(LotteryState.active(ledger),"cells")[7] == Symbol.HEART.ordinal(), "Snapshot never mutates server board");
        player.put(LotteryState.KEY, ledger);
        ledger = LotteryState.data(reload(player));
        active = LotteryState.active(ledger);
        check(Arrays.equals(com.sss.cryptoeconomy.PortNbt.intArray(active,"cells"), board) && LotteryState.mask(active, 4).equals(tinyStroke())
            && active.getIntOr("selected", 0) == 31 && active.getIntOr("revealed", 0) == 0, "Selection, hidden board and scratch mask survive restart");
        check(LotteryState.autoCell(active, random) == 4, "Auto finishes first partial cell");
        for (int i = 0; i < 5; i++) check(LotteryState.scratch(active, LotteryState.autoCell(active, random), LotteryScratch.full(false)), "Auto finishes selected cell");
        check(LotteryState.finish(active, 987654), "Settlement calculated from real rules");
        check(active.getLongOr("payout", 0L) == 1504 && active.getIntOr("tnt", 0) == 1 && active.getIntOr("factor", 0) == 0,
            "Unselected heart excluded and exact payout computed");
        LotteryState.prepare(ledger, active, account.balance(), true);
        player.put(LotteryState.KEY, ledger);
        ledger = LotteryState.data(reload(player));
        CompoundTag interrupted = ledger.getCompoundOrEmpty("operation").copy();
        account.setBalance(account.balance().add(BigInteger.valueOf(1504)));
        check(LotteryState.recover(ledger, OWNER, account), "Recover settlement after credit");
        check(account.balance().longValueExact() == 5501 && account.entries == 1, "Credit remains single and history recorded");
        ledger.put("operation", interrupted);
        check(LotteryState.recover(ledger, OWNER, account) && account.entries == 1
            && account.balance().longValueExact() == 5501, "Replayed settlement cannot duplicate history or credit");
        var snap = LotteryState.snapshot(ledger);
        var result = com.sss.cryptoeconomy.PortNbt.list(snap,"history", Tag.TAG_COMPOUND).getCompoundOrEmpty(0);
        check(LotteryState.repeatSource(ledger, OWNER, ID).getLongOr("price", 0L) == PRICE,
            "Repeat price comes from server-owned completion record");
        check(LotteryState.repeatSource(ledger, OWNER, new UUID(6, 8)) == null
            && LotteryState.repeatSource(ledger, new UUID(3, 6), ID) == null, "Stale and foreign repeat IDs are rejected");
        check(!result.contains("scratch64"), "Completed history omits bulky scratch masks");
        check(com.sss.cryptoeconomy.PortNbt.intArray(result,"cells")[7] == Symbol.HEART.ordinal() && result.getLongOr("completedAt", 0L) == 987654,
            "Completed snapshot has original board and stored date");
        check(!com.sss.cryptoeconomy.PortNbt.hasUuid(snap.getCompoundOrEmpty("active"),"id") && com.sss.cryptoeconomy.PortNbt.list(snap,"history", Tag.TAG_COMPOUND).size() == 1, "One active state at most");
        var stats = snap.getCompoundOrEmpty("stats").getCompoundOrEmpty("1");
        check(LotteryState.amount(stats, "complete").intValueExact() == 1
            && LotteryState.amount(stats, "treasures").intValueExact() == 5
            && LotteryState.amount(stats, "hearts").signum() == 0, "Only chosen cells enter statistics");
    }

    private static void rejectPurchase(CompoundTag ledger, CompoundTag ticket, BigInteger balance) {
        try {
            LotteryState.prepare(ledger, ticket, balance, false);
        } catch (IllegalStateException expected) {
            check(!ledger.contains("operation"), "Rejected purchase never journals a debit");
            return;
        }
        throw new AssertionError("Invalid or duplicate purchase accepted");
    }

    private static void verifyGeneratedBoards() {
        var random = new SplittableRandom(8857253);
        int[] board = new int[15];
        for (int i = 0; i < 100_000; i++) {
            int bonus = generate(Type.TREASURE, random, board);
            check(Arrays.stream(board).filter(s -> s == Symbol.STAR.ordinal()).count() <= 2, "Star limit");
            check(Arrays.stream(board).filter(s -> s == Symbol.HEART.ordinal()).count() <= 1, "Heart limit");
            check(Arrays.stream(board).filter(s -> s == Symbol.TNT.ordinal()).count() <= 2, "TNT limit");
            check(Arrays.stream(board).filter(s -> s == Symbol.COAL.ordinal()).count() <= 10, "Coal limit");
            check(evaluate(Type.TREASURE, board, 31, bonus).units() <= UNITS * 1200, "Bounded Treasure generated payout");
        }
        for (Type type : Type.values()) {
            double rtp = theoreticalRtp(type);
            check(rtp >= .98 && rtp <= 1 && maxFrequency(type) > 0, "Analytic RTP and positive maximum frequency");
        }
    }

    private static LotteryScratch tinyStroke() {
        long[] rows = new long[LotteryScratch.SIZE];
        rows[32] = 1L << 32;
        return new LotteryScratch(rows);
    }

    private static void verifyScratchAndLegacy() {
        var brush = new LotteryScratch();
        var empty = new LotteryScratch();
        check(brush.stamp(.5, .5, true, empty, empty), "Brush stamps a circle");
        check(brush.marked(32, 32) && brush.marked(32, 41) && !brush.marked(41, 41), "Round brush excludes square corners");
        check(brush.opacity(.5, .5) == 0 && brush.opacity(.86, .5) == 1, "Foil clears only where scratched");
        boolean transition = false;
        for (int px = 70; px < 90; px++) {
            double opacity = brush.opacity(px / 128d, .5);
            transition |= opacity > 0 && opacity < 1;
        }
        check(transition, "Foil includes fractional antialias coverage at scratched edge");
        check(!brush.revealed(true), "One stamp is below threshold");
        check(!brush.stamp(.5, .5, true, empty, empty), "Repeated stamp adds no scratch area");
        for (int i = 13; i < 53; i++) {
            for (double y : new double[]{.24, .5, .76}) brush.stamp(i / 64d, y, true, empty, empty);
        }
        check(brush.revealed(true) && !brush.marked(0, 0), "Continuous strokes reach the threshold within the round shape");
        long[] old = {1L << 18};
        var legacy = LotteryScratch.read(new long[0], old, 0);
        check(legacy.marked(16, 16) && legacy.marked(23, 23) && !legacy.marked(24, 23), "Legacy pixel expands to 8×8");

        int emerald = Symbol.EMERALD.ordinal(), diamond = Symbol.DIAMOND.ordinal();
        int[] oldBoard = {emerald, emerald, emerald, 0, 1, -1};
        check(evaluate(Type.LUCKY, oldBoard, ALL_LUCKY, 0, 0).units() == 3 * UNITS, "Old emerald ticket keeps 3x");
        check(evaluate(Type.LUCKY, oldBoard, ALL_LUCKY, 0, 1).units() == 5 * UNITS, "New emerald ticket pays 5x");
        int[] newBoard = {diamond, diamond, diamond, diamond, diamond, -1};
        check(evaluate(Type.LUCKY, newBoard, ALL_LUCKY, 0).units() == 9 * UNITS, "New diamond ticket pays 3x/6x/9x");
        check(LUCKY_WEIGHTS[diamond] == 1700 && LUCKY_WEIGHTS[emerald] == 1800, "Original numerical probabilities moved with payouts");
        check(Math.abs(theoreticalRtp(Type.LUCKY) - .9898525750825049) < 1e-12, "Lucky RTP unchanged");
        int[] fresh = {Symbol.AMETHYST.ordinal(), Symbol.COPPER.ordinal(), Symbol.LAPIS.ordinal(),
            Symbol.HEART.ordinal(), Symbol.TNT.ordinal()};
        var total = evaluate(Type.TREASURE, fresh, 31, 500);
        check(total.baseHundredths() == 105 && total.units() == 1050 && total.payout(PRICE) == 2632,
            "New fractions, heart and TNT settle with exact units and final floor");
    }

    private static void verifyLayout() {
        for (boolean fullscreen : new boolean[]{false, true}) {
            for (int width : new int[]{300, 320, 427, 600, 960, 1600}) {
                for (int height : new int[]{215, 240, 320, 540, 900}) {
                    GamblingLayout window = GamblingLayout.target(width, height, fullscreen);
                    int contentW = Math.max(window.width(), GamblingLayout.MIN_CONTENT_WIDTH);
                    int contentH = Math.max(window.height(), GamblingLayout.MIN_CONTENT_HEIGHT);
                    int boardW = contentW - window.sidebar() - 3 * GamblingTheme.GAP - window.controls() - 22;
                    var board = LotteryLayout.brushArea(new GamblingCards.Box(0, 0, boardW, contentH - 72));
                    for (Type type : Type.values()) {
                        var ticket = LotteryLayout.ticketBox(board, type);
                        check(ticket.w() <= board.w() && ticket.h() <= board.h(), "Ticket fits field");
                        for (int i = 0; i < type.cells; i++) {
                            var cell = LotteryLayout.cell(ticket, type, i);
                            check(cell.w() > 0 && cell.h() > 0 && ticket.contains(cell.x(), cell.y())
                                && ticket.contains(cell.x() + cell.w() - 1, cell.y() + cell.h() - 1), "Scratch cell fits visible ticket");
                            for (int j = 0; j < i; j++) {
                                var other = LotteryLayout.cell(ticket, type, j);
                                check(cell.x() >= other.x() + other.w() || other.x() >= cell.x() + cell.w()
                                    || cell.y() >= other.y() + other.h() || other.y() >= cell.y() + cell.h(), "Scratch cells never overlap");
                            }
                        }
                    }
                }
            }
        }
        System.out.println("Lottery geometry verified for 120 ticket, window size and layout combinations.");
    }

    private static void verifyRequestCodec() {
        var buffer = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
        try {
            long[] rows = new long[LotteryScratch.SIZE];
            rows[63] = Long.MIN_VALUE;
            var invalid = new GamblingNetwork.Request(GamblingNetwork.LOTTERY_SCRATCH, 3,
                OWNER, -1000, 0, 255, ID, new LotteryScratch(rows));
            var auto = new GamblingNetwork.Request(GamblingNetwork.LOTTERY_AUTO, 3, OWNER, 0, 0, 0, ID);
            GamblingNetwork.Request.CODEC.encode(buffer, invalid);
            GamblingNetwork.Request.CODEC.encode(buffer, auto);
            check(invalid.equals(GamblingNetwork.Request.CODEC.decode(buffer)) && auto.equals(GamblingNetwork.Request.CODEC.decode(buffer))
                && !buffer.isReadable(), "Scratch and auto retain the UUID and full 4096-bit mask");
            var repeat = new GamblingNetwork.Request(GamblingNetwork.LOTTERY_REBUY, 3, OWNER, 0, 0, 0, ID);
            GamblingNetwork.Request.CODEC.encode(buffer, repeat);
            check(repeat.equals(GamblingNetwork.Request.CODEC.decode(buffer)) && !buffer.isReadable(), "Repeat binds to the completed ticket UUID");
        } finally {
            buffer.release();
        }
    }

    private static CompoundTag reload(CompoundTag original) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        NbtIo.writeCompressed(original, output);
        return NbtIo.readCompressed(new ByteArrayInputStream(output.toByteArray()), net.minecraft.nbt.NbtAccounter.create(16 * 1024 * 1024));
    }

    private static void check(boolean passed, String label) {
        if (!passed) throw new AssertionError(label);
    }

    private static final class Account implements LotteryState.Account {
        private BigInteger balance;
        private int entries;

        Account(long balance) { this.balance = BigInteger.valueOf(balance); }
        @Override public BigInteger balance() { return balance; }
        @Override public void setBalance(BigInteger balance) { this.balance = balance; }
        @Override public void record(CompoundTag ticket) { entries++; }
    }
}

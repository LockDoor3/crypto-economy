package com.sss.gambling;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Random;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;

import static com.sss.gambling.SlotsRules.*;

public final class SlotsStateTest {
    public static void main(String[] args) throws IOException {
        verifyMotion();
        verifyRankings();
        verifyTokensAndPayouts();
        verifyStickyWild();
        verifyPurchaseStart();
        verifyFreeSpinCounter();
        verifyRepeatQuoteAndLines();
        verifyCardGeometry();
        require(SlotsEffects.intensity(4999, 100) == 1 && SlotsEffects.intensity(5000, 100) == 2
                && SlotsEffects.intensity(10_000, 100) == 3 && SlotsEffects.intensity(50_000, 100) == 5
                && SlotsEffects.intensity(100_000, 100) == 10, "Slots effect thresholds use actual cumulative payout");
        var scale = SlotsStatsView.rtpScale(BigDecimal.valueOf(1400));
        require(SlotsStatsView.rtpPixels(BigDecimal.valueOf(75), scale, 240) < 120
                && SlotsStatsView.rtpPixels(BigDecimal.valueOf(100), scale, 240) == 120
                && SlotsStatsView.rtpPixels(BigDecimal.valueOf(1400), scale, 240) > 120,
                "RTP indicator reserves space above break-even");
        long wager = 10_000;
        int buy = 3;
        var random = new Random(617909);
        var round = new SlotsRules.Round(wager, SlotsRules.cost(wager, buy), SlotsRules.initialBoard(), buy);
        var id = UUID.randomUUID();
        var player = new CompoundTag();
        require(SlotsState.canAdvance(player.getCompoundOrEmpty(SlotsState.STATE), true), "New slot session");
        while (round.active()) {
            var spin = SlotsRules.spin(round, random, true);
            var snapshot = SlotsState.save(id, round, spin);
            require(SlotsState.record(player, snapshot), "New spin written");
            require(!SlotsState.record(player, snapshot), "Duplicate spin rejected");
            var previous = player.getCompoundOrEmpty(SlotsState.STATE);
            require(!SlotsState.canAdvance(previous, true) || !round.active(), "Paid re-entry blocked");
            require(SlotsState.canAdvance(previous, false) == round.active(), "Resume only active session");
            var restored = SlotsState.load(previous);
            require(Arrays.equals(restored.board, round.board) && restored.remaining == round.remaining
                    && restored.superMultiplier == round.superMultiplier && restored.spent == round.spent
                    && restored.payout == round.payout, "Exact resume state");
            require(!SlotsState.steps(previous).isEmpty(), "Saved animation frames");
            round = restored;
        }
        SlotsState.tally(player, round);
        var stats = SlotsState.snapshot(player).getCompoundOrEmpty("statistics");
        require(stats.getLongOr("rounds", 0L) == 1 && stats.getLongOr("bought", 0L) == 1
                && stats.getLongOr("free", 0L) == round.spins && round.spins <= SlotsRules.MAX_BONUS_SPINS,
                "Purchased round counted once");
        require(round.payout >= 0 && round.payout <= wager * SlotsRules.MAX_WIN, "Payout bounded");
        require(SlotsRules.cost(10_001, 3) * 100 >= 10_001L * SlotsRules.BUYS.get(2).costHundredths(), "Buy price never rounds down");
        System.out.println("Verified Slots journal round-trip, duplicate-step guard, limits, and buy totals.");
    }

    private static void verifyTokensAndPayouts() throws IOException {
        for (int mode : new int[]{BASE, SECOND, BONUS}) {
            Round round = roundIn(mode);
            int[] grid = grid(false);
            grid[7] = TOKEN;
            grid[12] = TOKEN + 1;
            Step missingWin = playGrid(round, mode, grid).steps().get(0);
            require(missingWin.wins().isEmpty() && missingWin.activated() == 0 && missingWin.multiplier() == 1
                    && round.payout == 0 && round.board[7] == TOKEN, "Coins wait for a winning line");

            round = roundIn(mode);
            grid = grid(true);
            grid[7] = TOKEN;
            grid[12] = TOKEN + 1;
            var spin = playGrid(round, mode, grid);
            Step win = spin.steps().get(0);
            int neutral = mode == BONUS ? 0 : 1, factor = mode == BONUS ? 7 : 10;
            require(win.multiplierBefore() == neutral && win.multiplier() == factor
                    && win.activated() == ((1 << 7) | (1 << 12)), "Bonus adds coins and ordinary modes multiply them");
            require(win.wins().size() == 1 && win.payout() == VERTICAL[0] * (long) factor,
                    "Server payout uses the cascade factor");
            require(spin.steps().size() > 1, "Winning grid produces a cascade");
            for (int i = 1; i < spin.steps().size(); i++) {
                require(spin.steps().get(i).multiplierBefore() == neutral, "Reset after each cascade");
            }
            if (mode == BASE) verifyTerminalCheckpoint(round, spin);
        }

        Round superRound = roundIn(SUPER);
        int[] grid = grid(false);
        grid[7] = TOKEN;
        grid[12] = TOKEN + 1;
        var spin = playGrid(superRound, SUPER, grid);
        Step step = spin.steps().get(0);
        require(step.payout() == 0 && step.multiplier() == 10 && superRound.superMultiplier == 10
                && superRound.board[7] == -1 && superRound.board[12] == -1, "Super collects and removes on a losing grid");
        var id = UUID.randomUUID();
        var bytes = new ByteArrayOutputStream();
        NbtIo.writeCompressed(SlotsState.save(id, superRound, spin), bytes);
        var persisted = NbtIo.readCompressed(new ByteArrayInputStream(bytes.toByteArray()), net.minecraft.nbt.NbtAccounter.create(16 * 1024 * 1024));
        require(SlotsState.steps(persisted).get(0).getIntOr("activated", 0) == step.activated(), "Consumed cells serialized");
        superRound = SlotsState.load(persisted);
        require(superRound.superMultiplier == 10, "Super product survives disk serialization");
        require(SlotsState.superMultiplier(legacySuper(37)) == 37, "Legacy effective multiplier carries over");
        require(SlotsState.superMultiplier(legacySuper(0)) == 1, "Legacy zero initializes to one");
        require(SlotsState.superMultiplier(legacySuper(250)) == SUPER_MULTIPLIER_CAP, "Legacy product respects new cap");
        grid = grid(true);
        grid[12] = TOKEN + 2;
        step = playGrid(superRound, SUPER, grid).steps().get(0);
        require(step.multiplierBefore() == 10 && step.multiplier() == 100 && step.payout() == VERTICAL[0] * 100L,
                "2 × 5 × 10 survives reload and affects payout");
        step = playGrid(superRound, SUPER, grid(false)).steps().get(0);
        require(step.activated() == 0 && step.multiplier() == 100, "Consumed tokens do not reactivate");

        var upgrade = roundIn(BONUS);
        upgrade.board[9] = upgrade.board[19] = upgrade.board[29] = SUPER_SCATTER;
        grid = grid(true);
        grid[7] = TOKEN + 2;
        step = playGrid(upgrade, BONUS, grid).steps().get(0);
        require(step.multiplier() == 10 && upgrade.mode == SUPER && upgrade.superMultiplier == 1,
                "Bonus boost does not carry into Super Bonus");

        long wager = MAX_WAGER;
        var capped = new Round(wager, wager, initialBoard(), 3);
        capped.spins = 1;
        capped.payout = wager * MAX_WIN - 123;
        capped.superMultiplier = 50;
        grid = grid(true);
        grid[15] = TOKEN + 4;
        spin = playGrid(capped, SUPER, grid);
        require(spin.steps().get(0).payout() == 123 && spin.steps().get(0).multiplier() == SUPER_MULTIPLIER_CAP
                && spin.steps().size() == 1 && capped.payout == wager * MAX_WIN && !capped.active()
                && capped.remaining == 0 && capped.second == 0 && capped.completed == SUPER && capped.maxWin(),
                "Max Win caps total exactly, stops all queued modes, and does not overflow");
        require(applyBoost(0, TOKEN + 1, BONUS) == 5, "First 5x token in Bonus gives exactly 5x");
        require(applyBoost(50, TOKEN + 4, BASE) == 2500, "One-step products retain large combinations");
        require(applyBoost(MAX_WIN, TOKEN + 4, BASE) == MAX_WIN, "One-step product saturates safely");
        require(cascadePayout(wager, 0, Integer.MAX_VALUE, MAX_WIN) == wager * MAX_WIN, "Huge award stays in long range");
        verifyBonusCheckpoint();
        System.out.println("Verified Slots token activation, multiplication, persist/upgrade, terminal checkpoints and whole-round cap.");
    }

    private static void verifyStickyWild() throws IOException {
        var bonus = roundIn(BONUS);
        int[] grid = grid(false);
        grid[11] = WILD;
        Spin spin = playGrid(bonus, BONUS, grid);
        require(bonus.board[11] == WILD, "Bonus pins a newly drawn Wild");
        bonus.board[9] = bonus.board[19] = bonus.board[29] = SCATTER;
        int remaining = bonus.remaining;
        playGrid(bonus, BONUS, grid(false));
        require(bonus.board[11] == WILD && bonus.remaining == remaining - 1 + RETRIGGER,
                "Retrigger preserves Bonus Wild and grants spins");

        for (int code = BOOST_WILD; code < BOOST_WILD + WILD_TICKETS.length; code++) {
            var round = roundIn(SUPER);
            grid = grid(false);
            grid[0] = code;
            spin = playGrid(round, SUPER, grid);
            require(spin.steps().get(0).activated() == 0 && round.board[0] == code && round.superMultiplier == 1,
                    "A colored Wild remains unspent outside winning lines");

            var id = UUID.randomUUID();
            round = reload(SlotsState.save(id, round, spin));
            require(round.board[0] == code, "Unused colored Wild survives restart");
            grid = grid(true);
            // Overlapping lines all contain the same colored Wild.
            for (int c = 1; c < COLS; c++) grid[c * ROWS] = 0;
            spin = playGrid(round, SUPER, grid);
            Step win = spin.steps().get(0);
            int units = win.wins().stream().mapToInt(Win::units).sum();
            require(win.wins().size() > 1 && win.activated() == 1 && (win.removed() & 1) == 0
                    && win.multiplier() == boost(code) && win.payout() == (long) units * boost(code),
                    "A colored Wild counts once across overlapping winning lines and affects payouts");
            require(round.board[0] == WILD, "Activated boost becomes a pinned ordinary Wild");
            int product = round.superMultiplier;
            round = reload(SlotsState.save(id, round, spin));
            spin = playGrid(round, SUPER, grid);
            require(round.board[0] == WILD && (spin.steps().get(0).activated() & 1) == 0
                    && spin.steps().get(0).multiplierBefore() == product, "Spent Wild cannot reactivate after restart");
        }
    }

    private static Round reload(CompoundTag state) throws IOException {
        var bytes = new ByteArrayOutputStream();
        NbtIo.writeCompressed(state, bytes);
        return SlotsState.load(NbtIo.readCompressed(new ByteArrayInputStream(bytes.toByteArray()), net.minecraft.nbt.NbtAccounter.create(16 * 1024 * 1024)));
    }

    private static void verifyFreeSpinCounter() {
        for (int scatter : new int[]{SCATTER, SUPER_SCATTER}) {
            Round round = roundIn(BASE);
            int[] cells = grid(false);
            cells[0] = cells[10] = cells[20] = scatter;
            Spin spin = playGrid(round, BASE, cells);
            CompoundTag earned = SlotsState.save(UUID.randomUUID(), round, spin);
            require(earned.getIntOr("buy", 0) == 0 && spin.previousMode() == BASE
                    && spin.mode() == (scatter == SCATTER ? BONUS : SUPER)
                    && SlotsView.FreeSpinCounter.available(earned) == FREE_START,
                    "Normal play displays its full natural Bonus or Super Bonus award");
            earned.putInt("remaining", 0);
            require(SlotsView.FreeSpinCounter.available(earned) == 0, "Exhausted awards hide the counter");
        }
        for (int offer = 1; offer <= BUYS.size(); offer++) {
            Round bought = new Round(MIN_BUY, cost(MIN_BUY, offer), initialBoard(), offer);
            CompoundTag purchased = SlotsState.save(UUID.randomUUID(), bought,
                    new Spin(java.util.List.of(), BASE, bought.mode, 0));
            require(SlotsView.FreeSpinCounter.available(purchased) == BUYS.get(offer - 1).spins(),
                    "Purchased Bonus and Super Bonus use the same free spin counter");
        }
        Round second = roundIn(BASE);
        int[] cells = grid(false);
        cells[12] = TOTEM;
        Spin spin = playGrid(second, BASE, cells);
        require(SlotsView.FreeSpinCounter.available(SlotsState.save(UUID.randomUUID(), second, spin)) == 1,
                "Naturally awarded second-chance spin still appears");
        require(SlotsView.FreeSpinCounter.available(new CompoundTag()) == 0, "Ordinary play shows no award");
    }

    private static void verifyPurchaseStart() throws IOException {
        for (int offer = 1; offer <= BUYS.size(); offer++) {
            long cost = cost(MIN_BUY, offer);
            var round = new Round(MIN_BUY, cost, initialBoard(), offer);
            var id = UUID.randomUUID();
            var purchased = SlotsState.save(id, round, new Spin(java.util.List.of(), BASE, round.mode, 0));
            var state = new CompoundTag();
            require(purchased.getIntOr("spins", 0) == 0 && purchased.getIntOr("remaining", 0) == BUYS.get(offer - 1).spins()
                    && SlotsState.steps(purchased).isEmpty(), "Purchase snapshot precedes the first spin");
            require(SlotsState.record(state, purchased) && state.getCompoundOrEmpty(SlotsState.STATE).getLongOr("spent", 0L) == cost,
                    "Purchase checkpoint stores the cost before any spin");
            require(!SlotsState.record(state, purchased), "Duplicate purchase checkpoint is rejected");
            round = reload(state.getCompoundOrEmpty(SlotsState.STATE));
            Spin first = playGrid(round, round.mode, grid(false));
            var rolled = SlotsState.save(id, round, first);
            require(round.spins == 1 && round.remaining == BUYS.get(offer - 1).spins() - 1
                    && SlotsState.record(state, rolled) && rolled.getLongOr("spent", 0L) == cost,
                    "First free spin resumes the original paid purchase");
        }
    }

    private static void verifyCardGeometry() {
        for (int width : new int[]{156, 281, 468, 923}) {
            for (int height : new int[]{86, 122, 224, 400}) {
                var grid = new GamblingCards.Box(8, 75, width, height);
                for (int rows : new int[]{1, 2}) {
                    for (int i = 0; i < 3 * rows; i++) {
                        var cell = GamblingCards.cell(grid, 3, rows, 6, i);
                        require(grid.contains(cell.x(), cell.y()) && grid.contains(cell.x() + cell.w() - 1, cell.y() + cell.h() - 1)
                                && cell.contains(cell.center(), cell.y() + cell.h() / 2)
                                && !cell.contains(cell.x() + cell.w(), cell.y()), "Visible card bounds match input bounds");
                        if (i % 3 < 2)
                            require(GamblingCards.cell(grid, 3, rows, 6, i + 1).x() - cell.x() - cell.w() == 6,
                                    "Adjacent cards have a real gutter");
                    }
                }
            }
        }
        System.out.println("Verified compact and expanded card hitboxes.");
    }

    private static CompoundTag legacySuper(int coins) {
        var tag = new CompoundTag();
        tag.putInt("mode", SUPER);
        tag.putInt("coins", coins);
        return tag;
    }

    private static void verifyTerminalCheckpoint(Round round, Spin spin) {
        var journal = new CompoundTag();
        var snapshot = SlotsState.save(UUID.randomUUID(), round, spin);
        long payout = spin.steps().stream().mapToLong(Step::payout).sum();
        require(!round.active() && payout >= VERTICAL[0] * 10L, "Deterministic paid round is complete");
        require(SlotsState.record(journal, snapshot) && snapshot.getLongOr("payout", 0L) == payout
                && snapshot.getLongOr("spent", 0L) == round.spent, "Terminal checkpoint preserves stake and final payout");
        require(!SlotsState.record(journal, snapshot), "Duplicate terminal checkpoint is rejected");
        require(!SlotsState.canAdvance(journal.getCompoundOrEmpty(SlotsState.STATE), false), "Settled round cannot resume");
    }

    private static void verifyBonusCheckpoint() {
        long wager = MIN_BUY, cost = cost(wager, 3);
        var round = new Round(wager, cost, initialBoard(), 3);
        round.remaining = 2;
        int[] grid = grid(true);
        grid[12] = TOKEN + 1;
        var spin = playGrid(round, SUPER, grid);
        var id = UUID.randomUUID();
        var journal = new CompoundTag();
        require(round.active() && round.payout > 0, "First bonus spin has unsettled payout");
        var snapshot = SlotsState.save(id, round, spin);
        require(SlotsState.record(journal, snapshot) && snapshot.getLongOr("spent", 0L) == cost
                && snapshot.getBooleanOr("active", false), "Active checkpoint stores cost and interim payout");
        require(!SlotsState.record(journal, snapshot), "Replayed bonus step cannot overwrite the checkpoint");
        round = SlotsState.load(journal.getCompoundOrEmpty(SlotsState.STATE));
        spin = playGrid(round, SUPER, grid(true));
        require(!round.active() && spin.steps().get(0).multiplierBefore() == 5, "Restored bonus applies previous boost");
        snapshot = SlotsState.save(id, round, spin);
        require(SlotsState.record(journal, snapshot) && snapshot.getLongOr("spent", 0L) == cost
                && snapshot.getLongOr("payout", 0L) == round.payout && !snapshot.getBooleanOr("active", false),
                "Final checkpoint retains the entire base-stake payout");
        require(!SlotsState.record(journal, snapshot), "Replayed terminal spin cannot become a new checkpoint");
    }

    private static Round roundIn(int mode) {
        var round = new Round(100, 100, initialBoard(), mode == SUPER ? 3 : mode == BONUS ? 1 : 0);
        if (mode == SECOND) { round.spins = 1; round.second = 1; }
        return round;
    }

    private static int[] grid(boolean win) {
        int[] board = new int[CELLS];
        for (int i = 0; i < board.length; i++) board[i] = win && i < ROWS ? 0 : (i % ROWS + i / ROWS * 2) % 8;
        return board;
    }

    private static Spin playGrid(Round round, int mode, int[] grid) {
        var tickets = new ArrayList<Integer>();
        for (int i = 0; i < grid.length; i++) {
            if (sticky(round.board[i], mode)) continue;
            int code = grid[i], symbol = symbol(code), ticket = 0;
            for (int j = 0; j < symbol; j++) ticket += WEIGHTS[mode][j];
            if (symbol == WILD && mode == SUPER) {
                int variant = code == WILD ? WILD_TICKETS.length : code - BOOST_WILD;
                for (int j = 0; j < variant; j++) ticket += WILD_TICKETS[j];
            }
            tickets.add(ticket);
            if (token(code)) {
                int coinTicket = 0;
                for (int j = 0; j < code - TOKEN; j++) coinTicket += coinTickets(j);
                tickets.add(coinTicket);
            }
        }
        var random = new Random(26961) {
            private int index;
            @Override
            public int nextInt(int bound) { return index < tickets.size() ? tickets.get(index++) : super.nextInt(bound); }
        };
        return spin(round, random, true);
    }

    private static void verifyRepeatQuoteAndLines() {
        var summary = new CompoundTag();
        com.sss.cryptoeconomy.PortNbt.putUuid(summary,"id", UUID.randomUUID());
        summary.putInt("completed", SUPER);
        summary.putLong("wager", 50_000);
        require(SlotsPurchase.repeatOffer(summary) == 0, "Natural bonus does not offer a repeat");
        for (int offer = 1; offer <= BUYS.size(); offer++) {
            summary.putInt("buy", offer);
            var quote = SlotsPurchase.quote(summary, 1000, 50_000, offer, true);
            require(quote != null && quote.offer() == offer, "Repeat uses original offer even when it finishes as Super Bonus");
            require(quote.confirms(summary, 1001, 50_000, offer), "Repeat binds the settled round and its wager");
            require(!quote.confirms(summary, 1001, 50_001, offer), "Repeat rejects a changed wager");
            require(!quote.confirms(summary, 70_000, 50_000, offer), "Quote expires");
            var next = summary.copy();
            com.sss.cryptoeconomy.PortNbt.putUuid(next,"id", UUID.randomUUID());
            require(!quote.confirms(next, 1001, 50_000, offer), "Old quote cannot apply to the next round");
            next = summary.copy();
            next.putBoolean("active", true);
            require(!quote.confirms(next, 1001, 50_000, offer), "An active bonus cannot be repurchased");
        }
        require(SlotsLinePreview.categories().stream().map(java.util.List::size).toList().equals(java.util.List.of(5, 6, 12, 12, 16)),
            "Five preview groups contain all 51 server lines");
        for (var line : LINES) {
            require(SlotsLinePreview.units(line) == (line.cells().length == 5 ? VERTICAL[2] : HORIZONTAL[2]),
                "Preview payout comes from the live paytable");
        }
    }

    private static void verifyMotion() {
        int[] expected = {1000, 500};
        require(SlotsMotion.tokenTravel(0) == 320 && SlotsMotion.tokenTravel(1) == 160
                && SlotsMotion.tokenDuration(0) == 380 && SlotsMotion.tokenDuration(1) == 195,
                "Flight and flash fit inside per-token animation timing");
        for (int speed = 0; speed < expected.length; speed++) {
            int duration = expected[speed];
            require(SlotsMotion.duration(speed) == duration, "Original spin durations");
            for (int col = 0; col < SlotsRules.COLS; col++) {
                require(SlotsMotion.progress(speed, 0, col) == 0, "All reels start at rest");
                require(SlotsMotion.progress(speed, duration, col) == 1, "All reels settle on time");
                if (speed > 0) require(SlotsMotion.progress(speed, duration / 2, col) == .5, "Simultaneous reels");
            }
        }
        require(SlotsMotion.progress(0, 100, 0) > 0 && SlotsMotion.progress(0, 100, 5) == 0,
                "Normal reels start left to right");
        require(SlotsMotion.progress(0, 999, 0) == 1 && SlotsMotion.progress(0, 999, 5) < 1,
                "The last Normal reel settles last");
        require(Math.abs(SlotsMotion.travel(.13) + .20) < .000001, "A fifth-cell wind-up before dropping");
        require(SlotsMotion.REEL_ROWS >= 34 && SlotsMotion.REEL_ROWS <= 51, "Travel covers 2–3 times the original strip");
        require(SlotsMotion.progress(1, 215.25, 0) < SlotsMotion.progress(1, 215.50, 0),
                "Reels move between whole milliseconds");
        double last = SlotsMotion.travel(.13);
        for (int i = 131; i < 980; i++) {
            double travel = SlotsMotion.travel(i / 1000.0);
            require(travel > last, "Reels move down until the landing bounce");
            last = travel;
        }
        require(SlotsMotion.travel(.997) > SlotsMotion.REEL_ROWS && Math.abs(SlotsMotion.travel(1) - SlotsMotion.REEL_ROWS) < .000001,
                "Small bounce settles exactly on the target");
        require(Arrays.equals(SlotsMotion.fallOrigins(0b10101, 0, 5), new int[]{-3,-2,-1,1,3}),
                "New cascade symbols enter from the top");
        require(Arrays.equals(SlotsMotion.fallOrigins(0b10101, 2, 5), new int[]{0,1,3}),
                "A cascade fills the segment below a pinned symbol");
        System.out.println("Verified Slots reel direction, timing, landing and cascade entry.");
    }

    private static void verifyRankings() throws IOException {
        var player = new CompoundTag();
        require(SlotsRankings.read(SlotsState.snapshot(player).getCompoundOrEmpty(SlotsRankings.KEY), false).isEmpty(),
                "Old save has no fabricated entries");
        for (int i = 1; i <= 20; i++) {
            addWin(player, i, 100, 100, 3_000, i, 0);
            addWin(player, 20 + i, 1_000_000, 1_000_000, 2_000_000, i, 0);
        }
        // Apart from proving rejection of break-even results, this also verifies the actual cost of Bonus Buy.
        long buyCost = cost(10_000, 3);
        addWin(player, 41, 10_000, buyCost, buyCost, 0, 3);
        addWin(player, 1, 100, 100, 3_000, 1, 0);
        // An active state cannot rank even if its running payout is above the entry cost.
        var active = new SlotsRules.Round(10_000, buyCost, SlotsRules.initialBoard(), 3);
        active.payout = 2_000_000;
        SlotsRankings.record(player, new UUID(0, 42), active, 0, false);
        player.put("history", new net.minecraft.nbt.ListTag());
        var bytes = new ByteArrayOutputStream();
        NbtIo.writeCompressed(player, bytes);
        var reloaded = NbtIo.readCompressed(new ByteArrayInputStream(bytes.toByteArray()), net.minecraft.nbt.NbtAccounter.create(16 * 1024 * 1024));
        var restored = SlotsState.snapshot(reloaded).getCompoundOrEmpty(SlotsRankings.KEY);
        var multiplier = SlotsRankings.read(restored, false);
        var payout = SlotsRankings.read(restored, true);
        require(multiplier.size() == 20 && payout.size() == 20, "Each list is bounded independently");
        require(multiplier.get(0).id().equals(new UUID(0, 1)) && multiplier.get(19).id().equals(new UUID(0, 20)),
                "Multiplier ordering, duplicate check and stable oldest-first ties");
        require(payout.get(0).id().equals(new UUID(0, 21)) && payout.get(19).id().equals(new UUID(0, 40)),
                "Payout ordering independent of multiplier and history");
        long highWager = SlotsRules.MAX_WAGER;
        addWin(player, 43, highWager, highWager, highWager * SlotsRules.MAX_WIN, 0, 0);
        var cap = SlotsRankings.read(SlotsState.snapshot(player).getCompoundOrEmpty(SlotsRankings.KEY), false).get(0);
        require(cap.maxWin() && cap.payout() == highWager * SlotsRules.MAX_WIN, "Max Win and exact multiplier sort on large values");
        require(SlotsStatsView.percent(BigInteger.TEN, BigInteger.ZERO) == null, "Zero spending has no personal RTP");
        require(SlotsStatsView.percent(BigInteger.valueOf(75), BigInteger.valueOf(60)).equals(new BigDecimal("125.00")),
                "Personal RTP can exceed 100%");
        require(SlotsStatsView.percent(BigInteger.TEN.pow(120), BigInteger.TEN.pow(120)).equals(new BigDecimal("100.00")),
                "Lifetime RTP uses arbitrary-precision totals");
        System.out.println("Verified independent Slots top-20 lists, compressed save round-trip, duplicate and active-round guards, Max Win and personal RTP.");
    }

    private static void addWin(CompoundTag player, int id, long wager, long spent, long payout, long time, int buy) {
        var round = new SlotsRules.Round(wager, spent, SlotsRules.initialBoard(), buy);
        round.spins = 1;
        round.remaining = 0;
        round.payout = payout;
        SlotsRankings.record(player, new UUID(0, id), round, time, false);
    }

    private static void require(boolean valid, String rule) {
        if (!valid) throw new AssertionError(rule);
    }
}

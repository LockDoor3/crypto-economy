package com.sss.gambling;

import java.util.Arrays;
import java.util.Locale;
import java.util.SplittableRandom;

import static com.sss.gambling.SlotsRules.*;

public final class SlotsDistribution {
    private static final String[] SYMBOLS = {"Copper", "Iron", "Gold", "Diamond", "Emerald", "Netherite",
            "Golden Apple", "Enchanted Apple", "Totem", "Nether Star", "Heart of the Sea", "Wild", "Multiplier"};
    private static final String[] MODES = {"Base", "Second Chance", "Bonus", "Super Bonus"};
    private static final String[] GROUPS = {"vertical", "horizontal", "diagonal", "vee", "zigzag"};

    private static final class Sample {
        long spins, payingSteps, payouts, boostedEmc, tokenActivations, cappedSteps;
        final long[] wildActivations = new long[WILD_TICKETS.length];
        final long[] cells = new long[SYMBOLS.length];
        final long[] present = new long[SYMBOLS.length];
        final long[] lines = new long[HORIZONTAL.length];
        final long[] groups = new long[GROUPS.length];
        final long[] coinSeen = new long[COINS.length];
        final long[] coinApplied = new long[COINS.length];
        final long[] coinGenerated = new long[COINS.length];
        final long[] coinFinal = new long[COINS.length];
        final long[] coinRetained = new long[COINS.length];
        final long[] coinNoLine = new long[COINS.length];
        final double[] extraPayout = new double[COINS.length];
        final double[] paid = new double[HORIZONTAL.length];

        void record(Spin spin, long wager, long previousPayout, long[] accumulated, long[] wilds) {
            spins++;
            int seen = 0;
            for (int code : spin.steps().get(0).board()) {
                cells[symbol(code)]++;
                seen |= 1 << symbol(code);
            }
            for (int i = 0; i < present.length; i++) present[i] += seen >>> i & 1;
            boolean superBonus = spin.previousMode() == SUPER;
            long[] coins = superBonus ? accumulated : new long[COINS.length];
            for (int i = 0; i < spin.steps().size(); i++) {
                if (!superBonus) Arrays.fill(coins, 0);
                Step step = spin.steps().get(i);
                int units = 0;
                for (Win win : step.wins()) units += win.units();
                if (units > 0) payingSteps++;
                for (Win win : step.wins()) {
                    lines[win.symbol()]++;
                    String group = LINES.get(win.line()).group();
                    for (int j = 0; j < GROUPS.length; j++) if (GROUPS[j].equals(group)) groups[j]++;
                    paid[win.symbol()] += step.payout() * (win.units() / (double) units);
                }
                int payingCells = 0;
                for (Win win : step.wins()) for (int cell : LINES.get(win.line()).cells()) payingCells |= 1 << cell;
                for (int cell = 0; cell < CELLS; cell++) {
                    int code = step.board()[cell];
                    if (boostedWild(code)) {
                        boolean triggered = (step.activated() & 1 << cell) != 0;
                        require(triggered == (superBonus && (payingCells & 1 << cell) != 0), "Wild boosts only activate on a winning line");
                        if (triggered) {
                            wilds[code - BOOST_WILD]++;
                            wildActivations[code - BOOST_WILD]++;
                        }
                    }
                    if (!token(code)) continue;
                    int index = code - TOKEN;
                    if (i == 0) coinSeen[index]++;
                    if (i == spin.steps().size() - 1) coinFinal[index]++;
                    coinGenerated[index]++;
                    boolean applied = (step.activated() & 1 << cell) != 0;
                    require(applied == (superBonus || units > 0), "Coin activation is grid-wide, independent of line position");
                    if (units == 0) coinNoLine[index]++;
                    if (applied) {
                        coinApplied[index]++;
                        tokenActivations++;
                        coins[index]++;
                    } else coinRetained[index]++;
                }
                int cap = superBonus ? SUPER_MULTIPLIER_CAP : MAX_WIN;
                int product = spin.previousMode() == BONUS ? 0 : 1;
                double totalLog = 0;
                for (int j = 0; j < COINS.length; j++) {
                    totalLog += coins[j] * Math.log(COINS[j]);
                    if (spin.previousMode() == BONUS) product += coins[j] * COINS[j];
                    else for (long k = 0; k < coins[j] && product < cap; k++) product = Math.min(cap, product * COINS[j]);
                }
                if (superBonus) {
                    for (int j = 0; j < wilds.length; j++) {
                        int value = boost(BOOST_WILD + j);
                        totalLog += wilds[j] * Math.log(value);
                        for (long k = 0; k < wilds[j] && product < cap; k++) product = Math.min(cap, product * value);
                    }
                }
                product = Math.max(1, product);
                require(step.multiplier() == product, "Mode-specific boost matches server payout");
                long budget = wager * MAX_WIN - previousPayout;
                long plain = cascadePayout(wager, previousPayout, units, 1);
                long boosted = Math.min(MAX_WIN * (long) UNIT, (long) units * product);
                require(step.payout() == Math.min(budget, wager * boosted / UNIT), "Paid server multiplier");
                long difference = step.payout() - plain;
                boostedEmc += difference;
                payouts += step.payout();
                if (product >= cap) cappedSteps++;
                if (difference > 0) {
                    for (int j = 0; j < COINS.length; j++)
                        extraPayout[j] += difference * coins[j] * Math.log(COINS[j]) / totalLog;
                }
                previousPayout += step.payout();
            }
        }

        void print(int mode, double spent) {
            System.out.printf("%n%s | %d spins | %.5f paying cascades/spin%n", MODES[mode], spins, payingSteps / (double) spins);
            System.out.printf(Locale.ROOT, "Payout %d EMC | RTP contribution %.6f points | token uplift %d EMC / %.6f points | activated %d | capped steps %d%n",
                    payouts, 100 * payouts / spent, boostedEmc, 100 * boostedEmc / spent, tokenActivations, cappedSteps);
            System.out.println("Activated Sticky Wild boosts [2x, 5x, 10x]: " + Arrays.toString(wildActivations));
            System.out.println("Symbol | Draw weight | Cell % | Avg. per grid | Present % | Winning lines | RTP points | 5x count payout | 6x count payout");
            for (int i = 0; i < SYMBOLS.length; i++) {
                System.out.printf(Locale.ROOT, "%s | %.2f%% | %.4f%% | %.5f | %.4f%%", SYMBOLS[i], WEIGHTS[mode][i] / 100d,
                        100 * cells[i] / (spins * (double) CELLS), cells[i] / (double) spins, 100 * present[i] / (double) spins);
                if (i < lines.length) System.out.printf(Locale.ROOT, " | %d | %.5f | %.2f× | %.2f×", lines[i],
                        100 * paid[i] / spent, VERTICAL[i] / 100d, HORIZONTAL[i] / 100d);
                System.out.println();
            }
            System.out.println("Winning lines by " + Arrays.toString(GROUPS) + ": " + Arrays.toString(groups));
            System.out.println("Coin | Base chance/cell | First grid | Last grid | All draws | On no-line grid | Activated | Unused | Extra EMC/spin | Extra RTP points");
            for (int i = 0; i < COINS.length; i++) {
                System.out.printf(Locale.ROOT, "%d× | %.5f%% | %d | %d | %d | %d | %d | %d | %.8f | %.6f%n",
                        COINS[i], WEIGHTS[mode][TOKEN] * coinTickets(i) / 100_000.0, coinSeen[i], coinFinal[i],
                        coinGenerated[i], coinNoLine[i], coinApplied[i], coinRetained[i], extraPayout[i] / spins, 100 * extraPayout[i] / spent);
            }
        }
    }

    private static void require(boolean condition, String rule) {
        if (!condition) throw new AssertionError(rule);
    }

    public static void main(String[] args) {
        int rounds = Integer.parseInt(args[0]);
        long seed = Long.parseLong(args[1]), wager = Long.parseLong(args[2]);
        var random = new SplittableRandom(seed);
        var samples = new Sample[]{new Sample(), new Sample(), new Sample(), new Sample()};
        int buy = args.length > 3 ? Integer.parseInt(args[3]) : 0;
        long cost = cost(wager, buy);
        int[] carry = initialBoard();
        long[] gaps = new long[31];
        int gap = 0, longest = 0;
        double payoutSquares = 0, total = 0;
        long paying = 0;
        for (int i = 0; i < rounds; i++) {
            var round = new Round(wager, cost, buy == 0 ? carry : initialBoard(), buy);
            long[] accumulated = new long[COINS.length], wilds = new long[WILD_TICKETS.length];
            while (round.active()) {
                long paidBefore = round.payout;
                Spin spin = spin(round, random, true);
                samples[spin.previousMode()].record(spin, wager, paidBefore, accumulated, wilds);
            }
            carry = progress(round.board);
            if (round.payout == 0) gap++;
            else {
                if (gap > 0) gaps[Math.min(gap, gaps.length - 1)]++;
                longest = Math.max(longest, gap);
                gap = 0;
                paying++;
            }
            double ratio = round.payout / (double) cost;
            total += ratio;
            payoutSquares += ratio * ratio;
        }
        double mean = total / rounds;
        System.out.printf(Locale.ROOT, "Seed %d | %d rounds | wager %d | RTP %.5f%% | SD %.5f× | zero payouts %.4f%%%n",
                seed, rounds, wager, mean * 100, Math.sqrt(payoutSquares / rounds - mean * mean),
                100.0 * (rounds - paying) / rounds);
        System.out.printf("Completed zero-payout streaks by length (last bucket: 30+): %s; longest %d; trailing %d%n",
                Arrays.toString(gaps), longest, gap);
        for (int i = 0; i < samples.length; i++) if (samples[i].spins > 0) samples[i].print(i, rounds * (double) cost);
    }
}

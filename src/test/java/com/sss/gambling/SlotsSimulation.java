package com.sss.gambling;

import java.util.Arrays;
import java.util.HashSet;
import java.util.SplittableRandom;

public final class SlotsSimulation {
    private static final double[] CUTS = {0, 1, 1, 5, 25, 50, 100, 500, 1000, 5000, 10_000, 50_000, 50_000};

    public static void main(String[] args) {
        int rounds = args.length > 0 ? Integer.parseInt(args[0]) : 1_000_000;
        long seed = args.length > 1 ? Long.parseLong(args[1]) : 20261204;
        long wager = args.length > 2 ? Long.parseLong(args[2]) : 100;
        for (int[] table : SlotsRules.WEIGHTS) {
            require(Arrays.stream(table).sum() == 10_000, "Symbol weights");
        }
        var unique = new HashSet<String>();
        for (var line : SlotsRules.LINES) {
            require(unique.add(Arrays.toString(line.cells())), "Duplicate line");
            for (int cell : line.cells()) require(cell >= 0 && cell < SlotsRules.CELLS, "Line bounds");
        }
        require(unique.size() == 51, "Line count");
        require(SlotsRules.MAX_WAGER >= 1_000_000_000_000L, "Safe limit");
        if (args.length > 3) simulate(rounds, seed, wager, Integer.parseInt(args[3]));
        else for (int buy = 0; buy <= SlotsRules.BUYS.size(); buy++) simulate(rounds, seed, wager, buy);
    }

    private static void simulate(int n, long seed, long wager, int buy) {
        long spent = SlotsRules.cost(wager, buy);
        var random = new SplittableRandom(seed + buy);
        int[] carry = SlotsRules.initialBoard();
        long maximum = 0, wins = 0, profits = 0, bonuses = 0, supers = 0, second = 0, big = 0, max = 0,
                spins = 0, cascades = 0, free = 0;
        int maxCascades = 0, maxFree = 0;
        long[] buckets = new long[CUTS.length];
        double total = 0, batchSum = 0, batchMean = 0, m2 = 0;
        int batches = 0, batch = Math.max(1, n / 50);
        for (int i = 0; i < n; i++) {
            var round = new SlotsRules.Round(wager, spent, buy == 0 ? carry : SlotsRules.initialBoard(), buy);
            while (round.active()) SlotsRules.spin(round, random, false);
            if (buy == 0) carry = SlotsRules.progress(round.board);
            require(round.payout >= 0 && round.payout <= wager * SlotsRules.MAX_WIN, "Payout cap");
            maximum = Math.max(maximum, round.payout);
            wins += round.payout > 0 ? 1 : 0;
            profits += round.payout > spent ? 1 : 0;
            bonuses += round.bonuses > 0 ? 1 : 0;
            supers += round.supers > 0 ? 1 : 0;
            second += round.totems > 0 ? 1 : 0;
            big += round.payout / spent >= 50 ? 1 : 0;
            max += round.maxWin() ? 1 : 0;
            spins += round.spins;
            cascades += round.cascades;
            free += round.free;
            maxCascades = Math.max(maxCascades, round.cascades);
            maxFree = Math.max(maxFree, round.free);
            double multiplier = round.payout / (double) wager;
            int index = multiplier == 0 ? 0 : multiplier < 1 ? 1 : multiplier == 1 ? 2 : 3;
            while (index >= 3 && index < CUTS.length - 1 && multiplier >= CUTS[index]) index++;
            buckets[index]++;
            total += round.payout;
            batchSum += round.payout / (double) spent;
            if ((i + 1) % batch == 0) {
                double mean = batchSum / batch;
                double diff = mean - batchMean;
                batchMean += diff / ++batches;
                m2 += diff * (mean - batchMean);
                batchSum = 0;
            }
        }
        double error = batches > 1 ? 1.96 * Math.sqrt(m2 / (batches - 1) / batches) : Double.NaN;
        System.out.printf(java.util.Locale.ROOT,
                "buy=%d n=%d seed=%d stake=%d sumSpent=%.0f sumPaid=%.0f RTP=%.4f%% ±%.4f points, avgPaid=%.3f%n",
                buy, n, seed, wager, (double)n * spent, total, 100 * total / (n * (double)spent), 100 * error, total / n);
        System.out.printf(java.util.Locale.ROOT,
                "wins=%d profit=%d bonus=%d super=%d second=%d big=%d max=%d maximum=%.2fx spins=%.4f cascades=%.4f/%d free=%.4f/%d %s%n",
                wins, profits, bonuses, supers, second, big, max, maximum / (double)wager, spins / (double)n,
                cascades / (double)n, maxCascades, free / (double)n, maxFree, Arrays.toString(buckets));
    }

    private static void require(boolean valid, String rule) {
        if (!valid) throw new AssertionError(rule);
    }
}

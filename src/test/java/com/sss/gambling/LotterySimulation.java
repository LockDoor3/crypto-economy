package com.sss.gambling;

import java.util.Arrays;
import java.util.Locale;
import java.util.SplittableRandom;

final class LotterySimulation {
    public static void main(String[] args) {
        long sample = args.length == 0 ? 10_000_000L : Long.parseLong(args[0]);
        long seed = args.length < 2 ? 0x4c4f54544552594cL : Long.decode(args[1]);
        for (LotteryRules.Type type : LotteryRules.Type.values()) run(type, sample, seed);
    }

    private static void run(LotteryRules.Type type, long sample, long seed) {
        SplittableRandom rng = new SplittableRandom(seed + type.ordinal());
        int[] cells = new int[type.cells];
        long[] categories = new long[4], frequency = new long[LotteryRules.Symbol.values().length];
        long[] bonuses = new long[11], chosenBonuses = new long[11], tnt = new long[3];
        long[][] positions = new long[cells.length][frequency.length];
        long max = 0, big = 0, units = 0;
        double squared = 0;
        int picks = type == LotteryRules.Type.LUCKY ? LotteryRules.ALL_LUCKY : 31;
        for (long i = 0; i < sample; ++i) {
            int bonus = LotteryRules.generate(type, rng, cells);
            bonuses[bonus / 100]++;
            int stars = 0, hearts = 0, bombs = 0, coal = 0;
            for (int j = 0; j < cells.length; j++) {
                int symbol = cells[j];
                if (symbol < 0) continue;
                frequency[symbol]++;
                if (symbol == LotteryRules.Symbol.COAL.ordinal()) coal++;
                positions[j][symbol]++;
                if (symbol == LotteryRules.Symbol.STAR.ordinal()) stars++;
                if (symbol == LotteryRules.Symbol.HEART.ordinal()) hearts++;
                if (symbol == LotteryRules.Symbol.TNT.ordinal()) bombs++;
            }
            if (type == LotteryRules.Type.TREASURE && (stars > 2 || hearts > 1 || bombs > 2
                    || coal > 10)) {
                throw new AssertionError("Invalid generated board");
            }
            var result = LotteryRules.evaluate(type, cells, picks, bonus);
            if (result.max(type)) max++;
            if (result.big()) big++;
            if (result.units() > type.maximum * LotteryRules.UNITS) throw new AssertionError("Invalid maximum");
            int value = result.units();
            units += value;
            squared += (double) value * value;
            categories[value == 0 ? 0 : value < LotteryRules.UNITS ? 1 : value == LotteryRules.UNITS ? 2 : 3]++;
            chosenBonuses[result.bonusHundredths() / 100]++;
            tnt[result.tnt()]++;
        }
        double mean = (double) units / sample;
        double ci = 1.96 * Math.sqrt(Math.max(0, squared / sample - mean * mean) / (sample - 1));
        System.out.printf(Locale.ROOT, "%s n=%d theory=%.8f%% sample=%.8f%% 95%%CI=±%.8f pp avg=%.8fx big=%d max=%d theoryMax=%.8g%n",
            type, sample, 100 * LotteryRules.theoreticalRtp(type), 100 * mean / LotteryRules.UNITS,
            100 * ci / LotteryRules.UNITS, mean / LotteryRules.UNITS, big, max, LotteryRules.maxFrequency(type));
        System.out.println("zero/partial/refund/profit " + Arrays.toString(categories));
        System.out.println("symbol frequencies " + Arrays.toString(frequency));
        System.out.println("bonus counts (floor x index), generated " + Arrays.toString(bonuses)
            + ", selected " + Arrays.toString(chosenBonuses));
        System.out.println("selected TNT counts " + Arrays.toString(tnt));
        if (type == LotteryRules.Type.TREASURE) {
            for (int symbol = 0; symbol < frequency.length; ++symbol) {
                if (frequency[symbol] == 0) continue;
                long min = Long.MAX_VALUE, maxPosition = 0;
                for (long[] position : positions) {
                    min = Math.min(min, position[symbol]);
                    maxPosition = Math.max(maxPosition, position[symbol]);
                }
                System.out.printf(Locale.ROOT, "%s position frequency %.6f%%–%.6f%%%n",
                    LotteryRules.Symbol.values()[symbol], 100.0 * min / sample, 100.0 * maxPosition / sample);
            }
        }
    }
}

package com.sss.gambling;

import java.util.List;
import java.util.Locale;
import java.util.random.RandomGenerator;

final class CasesRules {
    static final int SPIN_MS = 4000;
    static final int POP_MS = 620;
    static final int WEIGHT_TOTAL = 100_000;
    static final int DIVINE = 6, SUPREME = 7, ITEM_COUNT = 8;
    private static final int LEGACY_ITEM_COUNT = 7;
    private static final int SUPREME_FLAG = 1 << 20;
    private static final int SUPREME_MULTIPLIER_BITS = 15;

    record Drop(int multiplier, int weight) {}

    enum Difficulty {
        EASY(drop(50, 43950), drop(75, 25400), drop(100, 15000), drop(150, 8000),
                drop(250, 4966), drop(500, 2482), drop(2500, 200), drop(7500, 2)),
        MEDIUM(drop(25, 37864), drop(50, 31100), drop(100, 15000), drop(200, 9953),
                drop(400, 4482), drop(1000, 1500), drop(5000, 100), drop(15000, 1)),
        HARD(drop(0, 25491), drop(25, 46000), drop(75, 12000), drop(250, 12512),
                drop(600, 3000), drop(2000, 896), drop(10000, 100), drop(30000, 1));

        static final List<Difficulty> ALL = List.of(values());
        final List<Drop> drops;

        Difficulty(Drop... drops) { this.drops = List.of(drops); }
        String key() { return "cases." + name().toLowerCase(Locale.ROOT); }

        int pick(RandomGenerator random) {
            return pick(random.nextInt(WEIGHT_TOTAL));
        }

        int pick(int ticket) {
            if (ticket < 0 || ticket >= WEIGHT_TOTAL) throw new IllegalArgumentException("Invalid case ticket");
            for (int i = 0; i < drops.size(); i++) {
                ticket -= drops.get(i).weight();
                if (ticket < 0) return i;
            }
            throw new IllegalStateException("Incomplete case drop table");
        }
    }

    record Outcome(Difficulty difficulty, int item, int multiplier) {
        int encode() {
            // Legacy results use bits 0–18. The marker reserves a separate layout for Supreme.
            if (item == SUPREME) return SUPREME_FLAG | (difficulty.ordinal() << SUPREME_MULTIPLIER_BITS) | multiplier;
            return ((difficulty.ordinal() * LEGACY_ITEM_COUNT + item) << 14) | multiplier;
        }
        long payout(long wager) { return GamblingRules.multiply(wager, multiplier, 100); }

        static boolean validDetail(int detail) {
            if ((detail & SUPREME_FLAG) == 0) return (detail >>> 14) < LEGACY_ITEM_COUNT * Difficulty.ALL.size();
            int difficulty = (detail ^ SUPREME_FLAG) >>> SUPREME_MULTIPLIER_BITS;
            return difficulty < Difficulty.ALL.size()
                    && (detail & 0x7FFF) == Difficulty.ALL.get(difficulty).drops.get(SUPREME).multiplier();
        }

        static Outcome decode(int detail) {
            if ((detail & SUPREME_FLAG) != 0) {
                int difficulty = (detail ^ SUPREME_FLAG) >>> SUPREME_MULTIPLIER_BITS;
                return new Outcome(Difficulty.ALL.get(difficulty), SUPREME, detail & 0x7FFF);
            }
            int index = detail >>> 14;
            return new Outcome(Difficulty.ALL.get(index / LEGACY_ITEM_COUNT), index % LEGACY_ITEM_COUNT, detail & 0x3FFF);
        }
    }

    static boolean isExactStakeReturn(int detail, long wager, long payout) {
        return wager > 0 && payout == wager && Outcome.validDetail(detail) && Outcome.decode(detail).multiplier() == 100;
    }

    static Outcome roll(int choice, RandomGenerator random) {
        Difficulty difficulty = Difficulty.ALL.get(choice);
        int item = difficulty.pick(random);
        return new Outcome(difficulty, item, difficulty.drops.get(item).multiplier());
    }

    private static Drop drop(int multiplier, int weight) { return new Drop(multiplier, weight); }
    private CasesRules() {}
}

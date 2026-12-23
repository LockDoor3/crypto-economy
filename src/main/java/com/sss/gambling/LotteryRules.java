package com.sss.gambling;

import java.util.Arrays;
import java.util.random.RandomGenerator;

final class LotteryRules {
    enum Type {
        LUCKY(6, 6, 1500), TREASURE(15, 5, 1200);

        final int cells;
        final int picks;
        final int maximum;

        Type(int cells, int picks, int maximum) {
            this.cells = cells;
            this.picks = picks;
            this.maximum = maximum;
        }

        static Type fromId(int id) {
            return switch (id) {
                case 0 -> LUCKY;
                case 1 -> TREASURE;
                default -> null;
            };
        }
    }

    enum Symbol {
        COAL, COPPER, IRON, GOLD, EMERALD, DIAMOND, APPLE, STAR, NETHERITE, HEART, TNT, AMETHYST, LAPIS, NUGGET
    }

    static final long MIN_PRICE = 1_000;
    // A unit is 1/400 of a wager. Even two TNT penalties remain exact.
    static final int UNITS = 400;
    static final int SCALE = 10_000;
    static final int REVISION = 1;
    private static final Symbol[] SYMBOLS = Symbol.values();
    static final Symbol[] LUCKY_SYMBOLS = {Symbol.COAL, Symbol.COPPER, Symbol.IRON, Symbol.GOLD,
        Symbol.EMERALD, Symbol.DIAMOND, Symbol.APPLE, Symbol.STAR};
    static final int[] LUCKY_WEIGHTS = {1497, 1100, 900, 1200, 1800, 1700, 1773, 30};
    static final int[] LUCKY_BASE = {0, 50, 100, 150, 500, 300, 1000, 5000};
    private static final int[] LEGACY_LUCKY_BASE = {0, 50, 100, 150, 300, 500, 1000, 5000};
    static final int[] LUCKY_BONUS = {0, 150, 200, 500, 1000};
    static final int[] LUCKY_BONUS_WEIGHTS = {8475, 1000, 410, 100, 15};
    static final Symbol[] TREASURE_COMMON = {Symbol.AMETHYST, Symbol.COPPER, Symbol.IRON, Symbol.LAPIS, Symbol.NUGGET,
        Symbol.GOLD, Symbol.DIAMOND, Symbol.EMERALD, Symbol.NETHERITE};
    static final int[] TREASURE_WEIGHTS = {4200, 2500, 1300, 700, 600, 330, 280, 80, 10};
    static final int COAL_MIN = 7, COAL_TRIALS = 3, COAL_TRIAL = 2388;
    static final int[] HEART_FACTORS = {2, 5, 10};
    static final int[] HEART_WEIGHTS = {9400, 550, 50};
    static final int STAR_TRIAL = 30;
    static final int HEART_TRIAL = 800;
    static final int TNT_TRIAL = 2800;
    static final int ALL_LUCKY = 0b111111;

    record Outcome(int units, int baseHundredths, int bonusHundredths, int tnt, int match, int symbol) {
        long payout(long price) {
            return Math.addExact(Math.multiplyExact(price / UNITS, units), price % UNITS * units / UNITS);
        }

        boolean big() {
            return units >= 50 * UNITS;
        }

        boolean max(Type type) {
            return units == type.maximum * UNITS;
        }
    }

    private LotteryRules() {}

    static boolean canRepresentPayout(Type type, long price) {
        return price >= MIN_PRICE && price <= Long.MAX_VALUE / type.maximum;
    }

    static int draw(RandomGenerator rng, int[] weights) {
        int roll = rng.nextInt(SCALE);
        for (int i = 0; i < weights.length; ++i) {
            roll -= weights[i];
            if (roll < 0) return i;
        }
        throw new IllegalStateException("Lottery weights must sum to 10,000");
    }

    static int generate(Type type, RandomGenerator rng, int[] cells) {
        if (type == Type.LUCKY) {
            for (int i = 0; i < 5; i++) cells[i] = draw(rng, LUCKY_WEIGHTS);
            cells[5] = -1;
            return LUCKY_BONUS[draw(rng, LUCKY_BONUS_WEIGHTS)];
        }
        int size = 0;
        for (int i = 0; i < 2; i++) {
            if (rng.nextInt(SCALE) < STAR_TRIAL) cells[size++] = Symbol.STAR.ordinal();
            if (rng.nextInt(SCALE) < TNT_TRIAL) cells[size++] = Symbol.TNT.ordinal();
        }
        int bonus = 0;
        if (rng.nextInt(SCALE) < HEART_TRIAL) {
            cells[size++] = Symbol.HEART.ordinal();
            bonus = 100 * HEART_FACTORS[draw(rng, HEART_WEIGHTS)];
        }
        int coal = COAL_MIN;
        for (int i = 0; i < COAL_TRIALS; i++) if (rng.nextInt(SCALE) < COAL_TRIAL) coal++;
        for (int i = 0; i < coal; i++) cells[size++] = Symbol.COAL.ordinal();
        while (size < cells.length) cells[size++] = TREASURE_COMMON[draw(rng, TREASURE_WEIGHTS)].ordinal();
        for (int i = cells.length - 1; i > 0; --i) {
            int j = rng.nextInt(i + 1);
            int swap = cells[i];
            cells[i] = cells[j];
            cells[j] = swap;
        }
        return bonus;
    }

    static int treasureValue(int symbol) {
        return switch (SYMBOLS[symbol]) {
            case AMETHYST -> 10;
            case COPPER -> 20;
            case IRON -> 50;
            case LAPIS -> 75;
            case NUGGET -> 100;
            case GOLD -> 150;
            case DIAMOND -> 200;
            case EMERALD -> 500;
            case NETHERITE -> 1000;
            case STAR -> 5000;
            default -> 0;
        };
    }

    static Outcome evaluate(Type type, int[] cells, int revealed, int bonus) {
        return evaluate(type, cells, revealed, bonus, REVISION);
    }

    static Outcome evaluate(Type type, int[] cells, int revealed, int bonus, int revision) {
        if (type == Type.LUCKY) {
            int seen = 0;
            for (int i = 0; i < 5; ++i) {
                if ((revealed & 1 << i) == 0) continue;
                seen += 1 << (3 * cells[i]);
            }
            int match = 0;
            int symbol = -1;
            for (int i = 0; i < LUCKY_SYMBOLS.length; i++) {
                int count = (seen >>> (3 * i)) & 7;
                if (count >= 3) {
                    match = count;
                    symbol = i;
                    break;
                }
            }
            int[] paytable = revision == 0 ? LEGACY_LUCKY_BASE : LUCKY_BASE;
            int base = symbol < 0 ? 0 : paytable[symbol] * (match - 2);
            int factor = (revealed & (1 << 5)) == 0 ? 0 : bonus;
            return new Outcome(base * (factor == 0 ? 100 : factor) / 25, base, factor, 0, match, symbol);
        }
        int base = 0, tnt = 0, factor = 0;
        for (int i = 0; i < cells.length; ++i) {
            if ((revealed & 1 << i) == 0) continue;
            int symbol = cells[i];
            if (symbol == Symbol.TNT.ordinal()) tnt++;
            else if (symbol == Symbol.HEART.ordinal()) factor = bonus;
            else base += treasureValue(symbol);
        }
        return new Outcome((base * (factor == 0 ? 100 : factor) / 25) >> tnt, base, factor, tnt, 0, -1);
    }

    static long choose(int n, int k) {
        if (k < 0 || k > n) return 0;
        long count = 1;
        for (int i = 1; i <= k; ++i) count = count * (n - i + 1) / i;
        return count;
    }

    static double binomial(int n, int k, double p) {
        return choose(n, k) * Math.pow(p, k) * Math.pow(1 - p, n - k);
    }

    static double luckyMatch(int symbol, int count) {
        return binomial(5, count, (double) LUCKY_WEIGHTS[symbol] / SCALE);
    }

    static double treasureMarginal(Symbol symbol) {
        return switch (symbol) {
            case COAL -> meanCoal() / 15;
            case STAR -> 2.0 * STAR_TRIAL / SCALE / 15;
            case HEART -> (double) HEART_TRIAL / SCALE / 15;
            case TNT -> 2.0 * TNT_TRIAL / SCALE / 15;
            default -> {
                int i = Arrays.asList(TREASURE_COMMON).indexOf(symbol);
                double ordinary = 1 - (2.0 * STAR_TRIAL + HEART_TRIAL + 2.0 * TNT_TRIAL) / SCALE / 15 - meanCoal() / 15;
                yield i < 0 ? 0 : ordinary * TREASURE_WEIGHTS[i] / SCALE;
            }
        };
    }

    static double meanCoal() {
        return COAL_MIN + (double) COAL_TRIALS * COAL_TRIAL / SCALE;
    }

    static double discovery(Symbol symbol) {
        int trials = symbol == Symbol.HEART ? 1 : 2;
        double chance = (double) (symbol == Symbol.HEART ? HEART_TRIAL : TNT_TRIAL) / SCALE;
        double result = 0;
        for (int count = 1; count <= trials; count++) {
            result += binomial(trials, count, chance) * (1 - (double) choose(15 - count, 5) / choose(15, 5));
        }
        return result;
    }

    static double theoreticalRtp(Type type) {
        if (type == Type.LUCKY) {
            double bonus = 0;
            for (int i = 0; i < LUCKY_BONUS.length; i++) {
                bonus += (double) Math.max(100, LUCKY_BONUS[i]) * LUCKY_BONUS_WEIGHTS[i] / SCALE / 100;
            }
            double base = 0;
            for (int i = 0; i < LUCKY_SYMBOLS.length; i++) {
                for (int count = 3; count <= 5; count++) base += luckyMatch(i, count) * LUCKY_BASE[i] * (count - 2) / 100;
            }
            return base * bonus;
        }
        double ordinary = 0;
        for (int i = 0; i < TREASURE_COMMON.length; i++) {
            ordinary += (double) treasureValue(TREASURE_COMMON[i].ordinal()) * TREASURE_WEIGHTS[i] / SCALE / 100;
        }
        double heart = 0;
        for (int i = 0; i < HEART_FACTORS.length; i++) heart += (double) HEART_FACTORS[i] * HEART_WEIGHTS[i] / SCALE;
        double result = 0;
        for (int stars = 0; stars <= 2; ++stars) {
            for (int hearts = 0; hearts <= 1; ++hearts) {
                for (int bombs = 0; bombs <= 2; ++bombs) {
                    double board = binomial(2, stars, (double) STAR_TRIAL / SCALE)
                        * binomial(1, hearts, (double) HEART_TRIAL / SCALE)
                        * binomial(2, bombs, (double) TNT_TRIAL / SCALE);
                    for (int s = 0; s <= stars; ++s) {
                        for (int h = 0; h <= hearts; ++h) {
                            for (int t = 0; t <= bombs; ++t) {
                                int common = 5 - s - h - t;
                                double picks = (double) choose(stars, s) * choose(hearts, h) * choose(bombs, t)
                                    * choose(15 - stars - hearts - bombs, common) / choose(15, 5);
                                int ordinaryCells = 15 - stars - hearts - bombs;
                                double meanTreasure = ordinary * (ordinaryCells - meanCoal()) / ordinaryCells;
                                result += board * picks * (50 * s + meanTreasure * common) * (h == 1 ? heart : 1) / (1 << t);
                            }
                        }
                    }
                }
            }
        }
        return result;
    }

    static double maxFrequency(Type type) {
        if (type == Type.LUCKY) return luckyMatch(Symbol.STAR.ordinal(), 5) * LUCKY_BONUS_WEIGHTS[4] / SCALE;
        // The fixed set of five selected positions must contain both stars, the heart and two netherite.
        double netherite = (double) TREASURE_WEIGHTS[TREASURE_WEIGHTS.length - 1] / SCALE;
        double commonPair = 0;
        for (int bombs = 0; bombs <= 2; bombs++) {
            for (int extra = 0; extra <= COAL_TRIALS; extra++) {
                int common = 12 - bombs, valuables = common - COAL_MIN - extra;
                commonPair += binomial(2, bombs, (double) TNT_TRIAL / SCALE)
                    * binomial(COAL_TRIALS, extra, (double) COAL_TRIAL / SCALE)
                    * choose(valuables, 2) / choose(12, 2);
            }
        }
        return commonPair * Math.pow((double) STAR_TRIAL / SCALE, 2) * HEART_TRIAL / SCALE
            * HEART_WEIGHTS[2] / SCALE * netherite * netherite / choose(15, 3) * choose(5, 3);
    }
}

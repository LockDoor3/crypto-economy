package com.sss.gambling;

import com.sss.cryptoeconomy.NumericInput;

import java.math.BigInteger;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Pattern;

final class GamblingRules {
    static final int SCALE = 10_000;
    static final int HUNDREDTHS = 100;
    static final int CRASH_MAX_MULTIPLIER = 1000 * HUNDREDTHS;
    static final long MAX_AMOUNT = 1_000_000_000_000L;
    private static final String EMC_SUFFIXES = "KkMmBbTtКкМмБбВвТт";
    private static final Pattern EMC_INPUT = Pattern.compile("([0-9]+(?:[.,][0-9]+)?)([" + EMC_SUFFIXES + "]*)");
    static final int ROULETTE_CHOICES = 6;
    static final int MINE_CELLS = 25;
    static final int MINES_SLOWDOWN_START = 50;
    private static final double MINES_GROWTH_SCALE = 20;
    private static final double CRASH_DOUBLING_MS = 7500;

    static long multiply(long wager, int numerator, int denominator) {
        return BigInteger.valueOf(wager).multiply(BigInteger.valueOf(numerator))
                .divide(BigInteger.valueOf(denominator)).longValueExact();
    }

    static boolean acceptsEmcInput(String text) {
        return text.chars().allMatch(c -> c >= '0' && c <= '9' || c == '.' || c == ','
                || EMC_SUFFIXES.indexOf(c) >= 0);
    }

    static long parseEmc(String text) {
        return Math.max(0, parseNonnegativeEmc(text));
    }

    static long parseNonnegativeEmc(String text) {
        var match = EMC_INPUT.matcher(text);
        if (!match.matches()) return -1;
        BigDecimal value = new BigDecimal(match.group(1).replace(',', '.'));
        if (value.signum() == 0) return 0;
        int exponent = 0;
        for (int i = match.start(2); i < match.end(2); i++) {
            exponent += switch (Character.toUpperCase(text.charAt(i))) {
                case 'K', 'К' -> 3;
                case 'M', 'М' -> 6;
                case 'B', 'Б', 'В' -> 9;
                default -> 12;
            };
            // Beyond this a nonzero value cannot fit, even with all available fractional digits.
            if (exponent - 19 > match.end(1) - match.start(1)) return -1;
        }
        try {
            return value.scaleByPowerOfTen(exponent).longValueExact();
        } catch (ArithmeticException ignored) {
            return -1;
        }
    }

    public static boolean rouletteIsRed(int number) {
        return switch (number) {
            case 1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36 -> true;
            default -> false;
        };
    }

    static boolean rouletteWins(int result, int choice) {
        if (result < 0 || result > 36 || choice < 0 || choice >= ROULETTE_CHOICES) return false;
        if (choice == 2) return result == 0;
        if (result == 0) return false;
        return switch (choice) {
            case 0 -> rouletteIsRed(result);
            case 1 -> !rouletteIsRed(result);
            default -> (result - 1) / 12 == choice - 3;
        };
    }

    static int rouletteWinningPockets(int choice) {
        return choice < 2 ? 18 : choice == 2 ? 1 : 12;
    }

    static long roulettePayout(long wager, int rtp, int choice) {
        return multiply(wager, rtp * 37, SCALE * rouletteWinningPockets(choice));
    }

    static double upgradeChance(long wager, long target, int rtp) {
        if (wager <= Long.MAX_VALUE / Math.max(1, rtp) && target <= Long.MAX_VALUE / SCALE)
            return (wager * rtp) / (double) (target * SCALE);
        return (wager * (double) rtp) / (target * (double) SCALE);
    }

    static long upgradeTarget(long wager, int chancePercent, int rtp) {
        if (wager <= 0 || wager == Long.MAX_VALUE) return 0;
        long max = upgradePayoutLimit(wager, rtp);
        if (max <= wager) return 0;
        long rounded = BigDecimal.valueOf(wager).multiply(BigDecimal.valueOf(rtp))
                .divide(BigDecimal.valueOf(chancePercent * 100L), 0, RoundingMode.HALF_UP)
                .min(BigDecimal.valueOf(max)).longValueExact();
        return Math.max(wager + 1, Math.min(max, rounded));
    }

    static boolean validAutoTarget(long target) {
        return target == 0 || target > HUNDREDTHS && target <= CRASH_MAX_MULTIPLIER;
    }

    static int parseCrashAutoTarget(String text) {
        if (text == null || !text.equals(text.strip())) return -1;
        BigDecimal multiplier = NumericInput.parse(text, false);
        if (multiplier == null || multiplier.scale() > 2) return -1;
        try {
            int target = multiplier.movePointRight(2).intValueExact();
            return target != 0 && validAutoTarget(target) ? target : -1;
        } catch (ArithmeticException ignored) {
            return -1;
        }
    }

    /** The Mines auto-open field takes a whole number of cells, not a USDT wager. */
    static int parseMineOpenCount(String text) {
        BigDecimal value = NumericInput.parse(text, false);
        if (value == null) return -1;
        try {
            return value.intValueExact();
        } catch (ArithmeticException ignored) {
            return -1;
        }
    }

    static boolean crashAutoReached(int now, int point, int target) {
        return target > 0 && now >= target && point >= target;
    }


    static long upgradePayoutLimit(long wager, int rtp) {
        // A 1% minimum chance means payout <= wager * RTP * 100.
        int numerator = Math.min(SCALE, rtp);
        return cappedPayout(wager, numerator, SCALE / 100);
    }

    static long cappedPayout(long wager, int numerator, int denominator) {
        return BigInteger.valueOf(wager).multiply(BigInteger.valueOf(numerator))
                .divide(BigInteger.valueOf(denominator)).min(BigInteger.valueOf(Long.MAX_VALUE)).longValueExact();
    }

    static int upgradeGrade(double chance) {
        if (chance < 0.05) return 0;
        if (chance < 0.35) return 1;
        if (chance <= 0.65) return 2;
        if (chance <= 0.85) return 3;
        return 4;
    }

    static int crashPoint(double sample, int rtp, int cap) {
        return (int) Math.min(cap, Math.floor((double) rtp / SCALE * HUNDREDTHS / sample));
    }

    static int crashAt(long millis) {
        return (int) Math.min(CRASH_MAX_MULTIPLIER, HUNDREDTHS * Math.pow(2, Math.max(0, millis) / CRASH_DOUBLING_MS));
    }

    static double crashTimeAt(double multiplier) {
        return CRASH_DOUBLING_MS * Math.log(Math.max(100, multiplier) / 100) / Math.log(2);
    }

    static int minesMask(java.util.random.RandomGenerator random, int mines) {
        int mask = 0;
        while (Integer.bitCount(mask) < mines) mask |= 1 << random.nextInt(MINE_CELLS);
        return mask;
    }

    static long minesPayout(long wager, int mines, int picks, int rtp) {
        BigInteger numerator = BigInteger.valueOf(rtp);
        BigInteger denominator = BigInteger.valueOf(SCALE);
        for (int i = 0; i < picks; i++) {
            numerator = numerator.multiply(BigInteger.valueOf(MINE_CELLS - i));
            denominator = denominator.multiply(BigInteger.valueOf(MINE_CELLS - mines - i));
        }
        if (numerator.compareTo(denominator.multiply(BigInteger.valueOf(MINES_SLOWDOWN_START))) <= 0) {
            return numerator.multiply(BigInteger.valueOf(wager)).divide(denominator).longValueExact();
        }

        return slowedMinesMultiplier(numerator, denominator).multiply(BigDecimal.valueOf(wager))
                .setScale(0, RoundingMode.DOWN).longValueExact();
    }

    static BigDecimal minesFullMultiplier(int mines, int rtp) {
        BigInteger numerator = BigInteger.valueOf(rtp), denominator = BigInteger.valueOf(SCALE);
        for (int i = 0; i < MINE_CELLS - mines; i++) {
            numerator = numerator.multiply(BigInteger.valueOf(MINE_CELLS - i));
            denominator = denominator.multiply(BigInteger.valueOf(MINE_CELLS - mines - i));
        }
        if (numerator.compareTo(denominator.multiply(BigInteger.valueOf(MINES_SLOWDOWN_START))) > 0)
            return slowedMinesMultiplier(numerator, denominator);
        // With all safe cells uncovered, the odds are 1 / C(25, mines).
        return new BigDecimal(numerator).divide(new BigDecimal(denominator));
    }

    private static BigDecimal slowedMinesMultiplier(BigInteger numerator, BigInteger denominator) {
        double rawMultiplier = numerator.doubleValue() / denominator.doubleValue();
        return BigDecimal.valueOf(MINES_SLOWDOWN_START
                + MINES_GROWTH_SCALE * StrictMath.log1p((rawMultiplier - MINES_SLOWDOWN_START) / MINES_GROWTH_SCALE));
    }

    private GamblingRules() {}
}




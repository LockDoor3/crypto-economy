package com.sss.gambling;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;

import static com.sss.gambling.GamblingNetwork.*;

final class GamblingWagers {
    static final BigInteger MAX_BALANCE = BigInteger.TEN.pow(EMC_DECIMAL_LENGTH).subtract(BigInteger.ONE);
    private static final BigInteger LONG_LIMIT = BigInteger.valueOf(Long.MAX_VALUE);
    private static final BigInteger UNRESTRICTED_BALANCE = MAX_BALANCE.subtract(LONG_LIMIT);

    static long maximum(Limits limits, int game, int choice, BigInteger balance) {
        BigDecimal numerator;
        int divisor = 100;
        switch (game) {
            case CRASH -> numerator = BigDecimal.valueOf(GamblingRules.CRASH_MAX_MULTIPLIER);
            case ROULETTE -> {
                if (choice < 0 || choice >= GamblingRules.ROULETTE_CHOICES) return 0;
                numerator = BigDecimal.valueOf(limits.rtp() * 37L);
                divisor = GamblingRules.SCALE * GamblingRules.rouletteWinningPockets(choice);
            }
            case UPGRADER -> {
                // A legal target must be strictly higher than the wager and fit in a long.
                long cap = balance != null && balance.compareTo(MAX_BALANCE) >= 0 ? 0 : Long.MAX_VALUE - 1;
                return capBalance(limits, cap, balance);
            }
            case MINES -> {
                if (choice < 1 || choice >= GamblingRules.MINE_CELLS) return 0;
                numerator = GamblingRules.minesFullMultiplier(choice, limits.rtp());
                divisor = 1;
            }
            case CASES -> {
                if (choice < 0 || choice >= CasesRules.Difficulty.ALL.size()) return 0;
                numerator = BigDecimal.valueOf(CasesRules.Difficulty.ALL.get(choice).drops.get(CasesRules.SUPREME).multiplier());
            }
            case SLOTS -> {
                numerator = BigDecimal.valueOf(SlotsRules.MAX_WIN);
                divisor = 1;
            }
            case LOTTERY -> {
                var type = LotteryRules.Type.fromId(choice);
                if (type == null) return 0;
                numerator = BigDecimal.valueOf(type.maximum);
                divisor = 1;
            }
            default -> { return 0; }
        }
        BigDecimal denominator = BigDecimal.valueOf(divisor);
        long cap = game == SLOTS ? SlotsRules.MAX_WAGER : maxForPayout(numerator, denominator, LONG_LIMIT);
        if (balance != null && balance.compareTo(UNRESTRICTED_BALANCE) > 0) {
            BigInteger headroom = MAX_BALANCE.subtract(balance);
            BigDecimal netNumerator = numerator.subtract(denominator);
            if (headroom.signum() < 0) return 0;
            if (netNumerator.signum() > 0) cap = Math.min(cap, maxForPayout(netNumerator, denominator, headroom));
        }
        return capBalance(limits, cap, balance);
    }

    private static long capBalance(Limits limits, long cap, BigInteger balance) {
        long global = limits.max() == 0 ? cap : Math.min(cap, limits.max());
        if (balance == null) return global;
        return balance.max(BigInteger.ZERO).min(BigInteger.valueOf(global)).longValueExact();
    }

    private static long maxForPayout(BigDecimal numerator, BigDecimal denominator, BigInteger bound) {
        // floor(payout) <= bound, or equivalently payout < bound + 1.
        return new BigDecimal(bound.add(BigInteger.ONE)).multiply(denominator)
                .divide(numerator, 0, RoundingMode.CEILING).subtract(BigDecimal.ONE)
                .min(BigDecimal.valueOf(Long.MAX_VALUE)).longValueExact();
    }

    private GamblingWagers() {}
}

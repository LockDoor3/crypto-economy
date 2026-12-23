package com.sss.mining;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/** Display-only projection. Settlement, hash boosts and the configured interval are unaffected. */
final class MiningRateDisplay {
    private static final BigDecimal TEN_SECOND_WINDOWS_PER_HOUR = BigDecimal.valueOf(360);
    private static final MathContext TINY_PRECISION = new MathContext(4, RoundingMode.HALF_UP);

    private MiningRateDisplay() {}

    static BigDecimal forTenSeconds(BigDecimal baseRate, long hash100) {
        return Yield.hourly(baseRate, hash100).divide(TEN_SECOND_WINDOWS_PER_HOUR, MathContext.DECIMAL128);
    }

    static String coin(BigDecimal amount) {
        return format(amount, 8, false);
    }

    // Keep only two visible digits after any leading fractional zeros for tiny estimates.
    static String tooltipCoin(BigDecimal amount) {
        if (amount.signum() != 0 && amount.abs().compareTo(new BigDecimal("0.01")) < 0)
            return amount.round(new MathContext(2, RoundingMode.DOWN)).toPlainString();
        return amount.setScale(2, RoundingMode.DOWN).stripTrailingZeros().toPlainString();
    }

    static String usdt(BigDecimal amount) {
        BigDecimal rounded=amount.setScale(2,RoundingMode.HALF_UP);
        return rounded.signum()==0&&amount.signum()>0?"< 0.01":com.sss.cryptoexchange.client.CompactAmounts.moneyFull(rounded);
    }

    private static String format(BigDecimal amount, int decimals, boolean fixed) {
        if (amount.signum() != 0 && amount.abs().compareTo(BigDecimal.ONE.scaleByPowerOfTen(-decimals)) < 0)
            return amount.round(TINY_PRECISION).stripTrailingZeros().toString();
        BigDecimal normal = amount.setScale(decimals, RoundingMode.HALF_UP);
        return (fixed ? normal : normal.stripTrailingZeros()).toPlainString();
    }
}

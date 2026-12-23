package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Shared spot preview/settlement arithmetic; these are in-game amounts only. */
public final class SpotMath {
    public static final BigDecimal MAX_BUY_USDT = BigDecimal.TEN.pow(24);
    private SpotMath() {}

    public static BigDecimal settle(BigDecimal notional, boolean buy) {
        return notional.setScale(8, buy ? RoundingMode.CEILING : RoundingMode.FLOOR);
    }

    public static BigDecimal buyQuantityCap(BigDecimal available, BigDecimal price) {
        return available.min(MAX_BUY_USDT).max(BigDecimal.ZERO).divide(price, 8, RoundingMode.DOWN);
    }
}

package com.sss.cryptoeconomy.achievement;

import java.math.BigInteger;
import java.math.BigDecimal;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Presentation only: never used by the server to award achievements. */
public final class AchievementDisplayProgress {
    private AchievementDisplayProgress() {}
    private static final BigInteger SCALE = BigInteger.valueOf(10_000);
    public record Condition(int basisPoints, boolean complete, boolean known, boolean belowPrecision) {}
    public record Summary(int basisPoints, int completed, List<Condition> conditions, boolean known) {
        public Summary { conditions = List.copyOf(conditions); }
        public boolean belowPrecision() { return conditions.size() == 1 && conditions.get(0).belowPrecision(); }
    }
    public static Summary summarize(AchievementRules.Card card, AchievementSupplyView supply, boolean earned) {
        var conditions = new ArrayList<Condition>();
        BigInteger numerator = BigInteger.ZERO, denominator = BigInteger.ONE;
        int completed = 0;
        boolean known = true;
        for (var requirement : card.requirements()) {
            BigInteger target = requirement.target(), current = requirement.current().min(target);
            boolean complete = earned || requirement.complete(), available = true, tiny = false;
            if (complete) current = target;
            else if (requirement.metric() == AchievementRules.Metric.WHOLE_COIN) {
                target = SCALE;
                available = supply != null && supply.known();
                current = available ? BigInteger.valueOf(Math.max(0, Math.min(9_999, supply.basisPoints()))) : BigInteger.ZERO;
                tiny = available && current.signum() == 0 && !supply.symbol().isEmpty();
            }
            int bp = current.multiply(SCALE).divide(target).intValueExact();
            conditions.add(new Condition(bp, complete, available, tiny));
            if (complete) completed++;
            known &= available;
            // Sum exact capped rational ratios; only truncate once, after averaging.
            numerator = numerator.multiply(target).add(current.multiply(denominator));
            denominator = denominator.multiply(target);
        }
        int mean = numerator.multiply(SCALE).divide(denominator.multiply(BigInteger.valueOf(conditions.size()))).intValueExact();
        return new Summary(mean, completed, conditions, known);
    }
    public static String percent(int basisPoints, boolean belowPrecision, Locale locale) {
        char separator = DecimalFormatSymbols.getInstance(locale).getDecimalSeparator();
        return (belowPrecision ? "<0.01" : BigDecimal.valueOf(basisPoints, 2).stripTrailingZeros().toPlainString()).replace('.', separator) + "%";
    }
}

package com.sss.cryptoexchange.client;

import com.sss.cryptoexchange.network.ExchangeWire;

import java.math.BigDecimal;
import java.util.List;

import static com.sss.cryptoexchange.client.ExchangeTheme.*;

/** Derives display rows from a single portfolio snapshot without touching renderer or widget state. */
final class ExchangeStatisticsModel {
    private ExchangeStatisticsModel() {}

    record StatMetric(String key, String value, String unit, String exact, int color) {}
    record StatGroup(String key, List<StatMetric> metrics) {}

    static List<StatGroup> groups(ExchangeWire.Account account, PortfolioAnalytics.Market statisticsMarket,
                                  int statisticsPeriod, PortfolioAnalytics.Summary summary,
                                  com.sss.mining.MiningStatistics.Summary miningStats, List<ExchangeWire.ShopTotals> shopStats) {
        var lifetime = statisticsPeriod == 4 && statisticsMarket == PortfolioAnalytics.Market.ALL ? account.stats() : null;
        BigDecimal realized = lifetime != null ? lifetime.realized() : summary == null ? null : summary.realized();
        BigDecimal unrealized = statisticsPeriod == 4 ? unrealizedByMarket(account, statisticsMarket) : null;
        BigDecimal total = unrealized == null || realized == null ? null : realized.add(unrealized);
        long wins = lifetime != null ? lifetime.wins() : summary == null ? -1 : summary.wins();
        long exits = lifetime != null ? lifetime.exits() : summary == null ? -1 : summary.exits();
        BigDecimal winRate = wins < 0 || exits < 1 ? null : PortfolioAnalytics.divide(
                BigDecimal.valueOf(wins).movePointRight(2), BigDecimal.valueOf(exits));

        BigDecimal fees = lifetime != null ? lifetime.legacyFees() && lifetime.fees().signum() == 0 ? null : lifetime.fees()
                : summary == null ? null : summary.fees();
        List<StatGroup> groups = new java.util.ArrayList<>(List.of(
                new StatGroup("account_overview", List.of(
                        stat("deposits", lifetime != null ? lifetime.deposits() : summary == null ? null : summary.deposits(), " USDT", VIOLET),
                        stat("withdrawals", lifetime != null ? lifetime.withdrawals() : summary == null ? null : summary.withdrawals(), " USDT", VIOLET),
                        stat(lifetime != null && lifetime.legacyFees() && fees != null ? "fees_known" : "fees", fees, " USDT", VIOLET),
                        stat("turnover", lifetime != null ? lifetime.turnover() : summary == null ? null : summary.turnover(), " USDT", VIOLET))),
                new StatGroup("profit_loss", List.of(
                        pnlStat("realized", realized), pnlStat("unrealized", unrealized), pnlStat("total_pnl", total),
                        pnlStat("best_trade", summary == null ? null : summary.best()),
                        pnlStat("worst_trade", summary == null ? null : summary.worst()),
                        pnlStat("average_profit", summary == null ? null : summary.averageProfit()),
                        pnlStat("average_loss", summary == null ? null : summary.averageLoss()),
                        stat("profit_factor", summary == null ? null : summary.profitFactor(), "", VIOLET))),
                new StatGroup("trading_performance", List.of(
                        statCount("trade_count", lifetime != null ? lifetime.trades() : summary == null ? -1 : summary.trades(), VIOLET),
                        stat("win_rate", winRate, "%", VIOLET),
                        statCount("liquidations", lifetime != null ? lifetime.liquidations() : summary == null ? -1 : summary.liquidations(), VIOLET),
                        new StatMetric("long_short_ratio", summary == null ? null : summary.longShort(), "", null, VIOLET)))));
        if (statisticsMarket == PortfolioAnalytics.Market.ALL) groups.add(new StatGroup("mining_stats", List.of(
                        miningStat("mining_estimate_10s", miningStats == null ? null : miningStats.tenSeconds()),
                        miningStat("mining_estimate_hour", miningStats == null ? null : miningStats.hourly()),
                        miningStat("mining_total", miningStats == null ? null : miningStats.totalMined()))));
        if(statisticsMarket==PortfolioAnalytics.Market.ALL){
            var totals=shopStats.size()==4?shopStats.get(Math.max(0,Math.min(3,statisticsPeriod-1))):null;
            groups.add(new StatGroup("shop_stats",List.of(
                    stat("shop_sale_total",totals==null?null:totals.received()," USDT",GREEN),
                    stat("shop_purchase_total",totals==null?null:totals.spent()," USDT",RED))));
            groups.add(new StatGroup("filter_realty",List.of(
                    stat("realty_spent",totals==null?null:totals.realtySpent()," USDT",RED))));
        }
        return groups;
    }

    private static BigDecimal unrealizedByMarket(ExchangeWire.Account account, PortfolioAnalytics.Market market) {
        if (market == PortfolioAnalytics.Market.ALL) return account.stats().unrealized();
        BigDecimal futuresPnl = BigDecimal.ZERO;
        for (var position : account.positions()) {
            if (position.unrealized() == null) return null;
            futuresPnl = futuresPnl.add(position.unrealized());
        }
        if (market == PortfolioAnalytics.Market.FUTURES) return futuresPnl;
        BigDecimal unrealized = account.stats().unrealized();
        return unrealized == null ? null : unrealized.subtract(futuresPnl);
    }

    private static StatMetric miningStat(String key, BigDecimal value) {
        if (value != null && value.signum() > 0 && value.compareTo(new BigDecimal("0.01")) < 0)
            return new StatMetric(key, "<0.01", "USDT", value.round(new java.math.MathContext(8))
                    .stripTrailingZeros().toPlainString() + " USDT", GREEN);
        return stat(key, value, " USDT", signColor(value));
    }

    private static StatMetric pnlStat(String key, BigDecimal value) {
        return stat(key, value, " USDT", signColor(value));
    }

    private static StatMetric stat(String key, BigDecimal value, String unit, int color) {
        return new StatMetric(key, value == null ? null : CompactAmounts.money(value), unit.strip(),
                value == null ? null : CompactAmounts.moneyFull(value) + unit, color);
    }

    private static StatMetric statCount(String key, long count, int color) {
        return new StatMetric(key, count < 0 ? null : CompactAmounts.groupedExact(BigDecimal.valueOf(count)), "", null, color);
    }

    static int signColor(BigDecimal value) {
        return value == null || value.signum() == 0 ? MUTED : value.signum() < 0 ? RED : GREEN;
    }
}

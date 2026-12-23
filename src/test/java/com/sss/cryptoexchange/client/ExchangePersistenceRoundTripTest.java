package com.sss.cryptoexchange.client;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.sss.cryptoeconomy.UnifiedConfig;
import com.sss.cryptoexchange.ExchangeConfig;
import com.sss.cryptoeconomy.PortConfigFixture;
import java.nio.file.Files;
import java.nio.file.Path;
import static com.sss.cryptoexchange.client.ExchangePreferences.*;

/** Round-trip through the same Forge client spec and TOML save/load used by ExchangeScreen, no game/world needed. */
public final class ExchangePersistenceRoundTripTest {
    private static void check(boolean ok, String label) { if (!ok) throw new AssertionError(label); }
    public static void main(String[] args) throws Exception {
        Class.forName(ExchangeConfig.class.getName());
        var spec=UnifiedConfig.clientBuilder().build();
        var field=UnifiedConfig.class.getDeclaredField("clientSpec");
        field.setAccessible(true);
        var previous=field.get(null);
        field.set(null,spec);
        Path path=Files.createTempFile("exchange-client-persistence-", ".toml");
        try {
            try(var cfg=CommentedFileConfig.builder(path).sync().build()) {
                cfg.load(); PortConfigFixture.bind(spec, cfg, path);
                var p=ExchangePreferences.load();
                check(!p.advancedView && p.currentTab()==Tab.PORTFOLIO,"fresh simple wallet");
                p.visit(Tab.HISTORY); p.historyFilter=HistoryFilter.REALTY; p.visit(Tab.SETTINGS);
                check(p.switchMode()==Tab.SPOT,"first advanced workspace");
                p.visit(Tab.FUTURES); p.futuresBuying=false; p.futuresKind="limit";
                p.spotBuying=false; p.spotKind="trailing_percent"; p.simpleRange=SimpleRange.MONTH;
                p.portfolioPeriod=1; p.statisticsPeriod=2; p.statisticsMarket=PortfolioAnalytics.Market.FUTURES;
                p.portfolioStats=true; p.sort=Sort.VOLUME; p.notifications=false;
                p.visit(Tab.SETTINGS);
                check(p.switchMode()==Tab.HISTORY,"return to previous simple workspace");
                p.visit(Tab.HISTORY); p.save();
            }
            try(var cfg=CommentedFileConfig.builder(path).sync().build()) {
                cfg.load(); PortConfigFixture.bind(spec, cfg, path);
                var q=ExchangePreferences.load();
                check(!q.advancedView && q.currentTab()==Tab.HISTORY && q.historyFilter==HistoryFilter.REALTY,"reopen persisted simple history");
                check(q.switchMode()==Tab.FUTURES && !q.futuresBuying && q.futuresKind.equals("limit"),"reopen advanced workspace");
                check(!q.spotBuying && q.spotKind.equals("trailing_percent") && q.sort==Sort.VOLUME,"independent spot selectors");
                check(q.simpleRange==SimpleRange.MONTH && q.portfolioPeriod==1 && q.statisticsPeriod==2,"chart periods");
                check(q.statisticsMarket==PortfolioAnalytics.Market.FUTURES && q.portfolioStats && !q.notifications,"display choices");
                q.visit(Tab.FUTURES); q.save();
            }
            try(var cfg=CommentedFileConfig.builder(path).sync().build()) {
                cfg.load(); PortConfigFixture.bind(spec, cfg, path);
                var q=ExchangePreferences.load();
                check(q.advancedView && q.currentTab()==Tab.FUTURES,"reopen advanced futures");
                ExchangeConfig.writeUiPreferences("{\"simpleTab\":\"FUTURES\",\"simpleWorkspace\":\"SETTINGS\",\"advancedTab\":\"bad\",\"futuresKind\":\"take_profit\",\"statisticsPeriod\":99,\"sort\":\"bad\"}");
                var invalid=ExchangePreferences.load();
                check(invalid.currentTab()==Tab.PORTFOLIO && invalid.simpleWorkspace==Tab.PORTFOLIO && invalid.advancedTab==Tab.SPOT,"invalid route fallback");
                check(invalid.futuresKind.equals("market") && invalid.statisticsPeriod==4 && invalid.sort==Sort.NAME,"unsafe selector fallback");
                ExchangeConfig.writeUiPreferences("{\"advancedView\":true,\"notifications\":false}");
                var old=ExchangePreferences.load();
                check(old.advancedView && !old.notifications && old.currentTab()==Tab.SPOT && old.simpleRange==SimpleRange.DAY,"old file migration");
            }
        } finally {field.set(null,previous);Files.deleteIfExists(path);}
        System.out.println("PASS: actual client preference TOML reopen, per-view navigation, filters and safe selectors");
    }
}

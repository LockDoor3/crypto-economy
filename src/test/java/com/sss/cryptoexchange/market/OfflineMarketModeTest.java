package com.sss.cryptoexchange.market;

import com.sss.cryptoexchange.economy.MarketAsset;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

public final class OfflineMarketModeTest {
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
    private static void price(MarketData.Quote quote,String expected){
        check(quote!=null&&quote.price().compareTo(new BigDecimal(expected))==0,"Unexpected price: "+quote);
    }
    private static MarketData.Quote tick(String price, Instant timestamp) {
        return new MarketData.Quote(new BigDecimal(price), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, timestamp);
    }

    private static void spotPairs(MarketData market, Instant stamp) throws Exception {
        var field = MarketData.class.getDeclaredField("pairs");
        field.setAccessible(true);
        var constructor = field.getType().getDeclaredConstructor(Instant.class, Map.class);
        constructor.setAccessible(true);
        field.set(market, constructor.newInstance(stamp, Map.of(
                MarketAsset.ATOM, MarketData.PairStatus.TRADING, MarketAsset.BTC, MarketData.PairStatus.TRADING)));
    }

    private static void staleAsset(MarketData market, AtomicBoolean toggle) throws Exception {
        var now = Instant.now();
        spotPairs(market, now);
        var btc = tick("51001", now);
        var old = tick("0.987", now.minusSeconds(12));
        market.acceptSpotQuotes(Map.of(MarketAsset.BTC, btc), now);
        market.acceptSpotQuotes(Map.of(MarketAsset.BTC, btc), now);
        var legacy = market.lastSpotDisplay(MarketAsset.ATOM, now);
        check(legacy != null && legacy.ageMillis() == null, "Legacy saved display has unknown origin time");
        market.acceptSpotQuotes(Map.of(MarketAsset.ATOM, old, MarketAsset.BTC, btc), now);
        check(!market.fixedPriceMode(), "One stale coin must not freeze the whole spot market");
        price(market.tradeQuote(MarketAsset.BTC, now), "51001");
        check(market.quote(MarketAsset.ATOM, now) == null, "Live quote channel excludes stale ATOM");
        check(market.tradeQuote(MarketAsset.ATOM, now) == null, "Cannot trade using display quote");
        var shown = market.lastSpotDisplay(MarketAsset.ATOM, now);
        check(shown != null && shown.price().compareTo(new BigDecimal("0.987")) == 0
                && shown.ageMillis() == 12000L, "Original age and price are preserved");
        market.acceptSpotQuotes(Map.of(MarketAsset.ATOM, tick("0.980", now.minusSeconds(15)),
                MarketAsset.BTC, btc), now.plusSeconds(1));
        shown = market.lastSpotDisplay(MarketAsset.ATOM, now.plusSeconds(1));
        check(shown != null && shown.price().compareTo(new BigDecimal("0.987")) == 0
                && shown.ageMillis() == 13000L, "Out-of-order data cannot rewind the displayed quote");
        market.acceptSpotQuotes(Map.of(MarketAsset.BTC, btc), now.plusSeconds(2));
        shown = market.lastSpotDisplay(MarketAsset.ATOM, now.plusSeconds(2));
        check(shown != null && shown.ageMillis() == 14000L, "Missing pair update does not clear the display");
        var freshAt = now.plusSeconds(3);
        market.acceptSpotQuotes(Map.of(MarketAsset.ATOM, tick("0.999", freshAt), MarketAsset.BTC, btc), freshAt);
        price(market.tradeQuote(MarketAsset.ATOM, freshAt), "0.999");
        check(market.tradeQuote(MarketAsset.ATOM, freshAt.plusSeconds(11)) == null,
                "Fresh quote expires before trade execution");
        toggle.set(false);
        check(market.lastSpotDisplay(MarketAsset.ATOM, freshAt) == null, "Manual OFF is not stale display");
        price(market.tradeQuote(MarketAsset.ATOM, freshAt), "0.985");
        toggle.set(true);
        check(market.lastSpotDisplay(MarketAsset.ATOM, freshAt) == null, "Reconnect uses the global frozen state");
        check(market.tradeQuote(MarketAsset.ATOM, freshAt) == null, "Reconnect does not re-enable stale trades");
    }

    public static void main(String[] args) throws Exception {
        var dir=Files.createTempDirectory("eco-offline-market");
        var supply=dir.resolve("supply.json");
        var cached=dir.resolve(com.sss.cryptoeconomy.WorldDataPaths.LAST_SPOT);
        var toggle=new AtomicBoolean(true);
        var settings=new MarketData.Settings(1000,10000,3600,300);
        var now=Instant.now();
        try {
            try(var first=new MarketData(supply,settings,toggle::get,false)){
                check(first.spotHealth()==MarketData.Health.FROZEN,"First connection absent is read-only");
                for(var asset:MarketAsset.values()){
                    check(first.quote(asset,now)!=null,"All assets have a fallback: "+asset);
                    check(first.supply(asset).circulating().signum()>0,"All assets enforce supply caps: "+asset);
                    check(first.tradeQuote(asset,now)==null,"No disconnected executions");
                }
                price(first.quote(MarketAsset.BTC,now),"47101.582");
            }
            Files.writeString(cached,"{\"BTC\":\"51000.1234\",\"ATOM\":\"0.986\"}");
            try(var market=new MarketData(supply,settings,toggle::get,false)){
                price(market.quote(MarketAsset.BTC,now),"51000.1234");
                price(market.quote(MarketAsset.ATOM,now),"0.986");
                check(market.tradeQuote(MarketAsset.BTC,now)==null,"Cache is not tradable on outage");
                toggle.set(false);
                check(market.spotHealth()==MarketData.Health.STATIC,"Manual off uses static market");
                price(market.tradeQuote(MarketAsset.BTC,now),"47101.582");
                check(market.futuresQuote(MarketAsset.BTC,now)==null,"No offline futures");
                check(market.candles(MarketAsset.BTC,"1m",0).join().isEmpty(),"No network candles offline");
                toggle.set(true);
                check(market.tradeQuote(MarketAsset.BTC,now)==null,"Online mode cannot execute before fresh quotes");
                price(market.quote(MarketAsset.BTC,now),"51000.1234");
            }
            try (var market = new MarketData(supply, settings, toggle::get, false)) {
                staleAsset(market, toggle);
            }
        }finally{
            Files.deleteIfExists(cached);
            Files.deleteIfExists(dir);
        }
        System.out.println("Verified 20 static prices and caps, persistent last-spot fallback and stale ATOM display isolated from execution.");
    }
}

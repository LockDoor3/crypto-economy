package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.MinecraftServer;

/** All wallet-derived facts are read from the serial ledger, never supplied by a client. */
public final class AchievementEconomyStats {
    private AchievementEconomyStats(){}
    public record Snapshot(BigInteger wealth,BigInteger cryptoValue,long trades,BigInteger realized,
                           boolean wholeCoin,long payouts,BigInteger miningUsdt,boolean miningPartial) {}
    private static BigInteger cents(BigDecimal value){return value.movePointRight(2).setScale(0,RoundingMode.FLOOR).toBigIntegerExact();}
    public static CompletableFuture<Snapshot> read(MinecraftServer server,UUID owner){
        var world=EconomyLifecycle.get(server);
        if(world==null)return CompletableFuture.failedFuture(new IllegalStateException("Economy unavailable"));
        return world.submit(ledger->snapshot(world,ledger,owner));
    }
    static Snapshot snapshot(WorldEconomy world,UsdtLedger ledger,UUID owner){
        var now=Instant.now();
        return snapshot(ledger,owner,asset->{var q=world.markets.quote(asset,now);return q==null?null:q.price();},
                asset->{var s=world.markets.supply(asset);return s==null?null:s.circulating();});
    }
    static Snapshot snapshot(UsdtLedger ledger,UUID owner,java.util.function.Function<MarketAsset,BigDecimal> price,
                             java.util.function.Function<MarketAsset,BigDecimal> circulating){
            BigDecimal coins=BigDecimal.ZERO; boolean whole=false;
            for(var asset:MarketAsset.values()){
                var held=ledger.spotBalance(owner,asset);
                if(held.signum()==0)continue;
                var quote=price.apply(asset);
                if(quote!=null && quote.signum()>0)coins=coins.add(held.multiply(quote));
                whole|=ledger.ownsEntireSupply(owner,asset,circulating.apply(asset));
            }
            var trading=ledger.stats(owner);var mining=ledger.miningAchievementTotals(owner);
            return new Snapshot(cents(ledger.balance(owner).available().add(coins)),cents(coins),trading.trades(),cents(ledger.achievementTradingProfit(owner)),
                    whole,mining.receipts(),cents(mining.valuedUsdt()),mining.partial());
    }
}

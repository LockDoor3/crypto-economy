package com.sss.cryptoexchange.economy;

import net.minecraft.server.MinecraftServer;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/** Server-only credits to the recipient's virtual spot holdings. */
public final class MiningWallet {
    private MiningWallet() {}
    @FunctionalInterface interface Posting {BigDecimal run() throws java.io.IOException;}
    /** A UI switch to OFF returns only after any already-started credit finishes. Queued work
     * re-checks at the ledger, not just when submitted. A zero result never advances Paid. */
    static BigDecimal postIfEnabled(Posting posting)throws java.io.IOException{
        synchronized(com.sss.cryptoeconomy.MiningPayoutSettings.class){
            return com.sss.cryptoeconomy.MiningPayoutSettings.enabled()?posting.run():BigDecimal.ZERO;
        }
    }

    public record Outstanding(UUID player,String symbol,BigDecimal paid,BigDecimal due) {}
    public record Credit(BigDecimal paid, BigDecimal due) {}

    /** Reserve synchronously with spot orders; only the minute payout writes to the journal. */
    public static BigDecimal reserve(MinecraftServer server,UUID recipient,String symbol,BigDecimal amount){
        if(!com.sss.cryptoeconomy.MiningPayoutSettings.enabled())return BigDecimal.ZERO;
        var world=EconomyLifecycle.get(server);
        var ledger=world==null?null:world.ledgerIfReady();
        if(ledger==null)return BigDecimal.ZERO;
        var asset=MarketAsset.valueOf(symbol);
        var supply=world.markets.supply(asset);
        return ledger.reserveMining(recipient,asset,amount,supply==null?null:supply.circulating());
    }

    /** 0: at least one base unit is free; 6: exhausted; 7: limit not available yet. */
    public static int supplyStatus(MinecraftServer server,String symbol){
        var world=EconomyLifecycle.get(server);
        var ledger=world==null?null:world.ledgerIfReady();
        if(ledger==null)return 7;
        var asset=MarketAsset.valueOf(symbol);
        var supply=world.markets.supply(asset);
        return ledger.miningSupplyStatus(asset,supply==null?null:supply.circulating());
    }
    public record Result(BigDecimal sent, Throwable error) {}

    /** One exchange task per player-minute; separate receipts let a failed coin retry safely. */
    public static CompletableFuture<java.util.Map<String,Result>> batch(MinecraftServer server, UUID player,
                                      java.util.Map<String,Credit> requests) {
        var world=EconomyLifecycle.get(server);
        if(world==null)return CompletableFuture.failedFuture(new IllegalStateException("Exchange offline"));
        var immutable=java.util.Map.copyOf(requests);
        return world.submit(ledger->{
            var results=new java.util.LinkedHashMap<String,Result>();
            for(var entry:immutable.entrySet()){
                try{
                    var asset=MarketAsset.valueOf(entry.getKey());
                    var supply=world.markets.supply(asset);
                    var amount=postIfEnabled(()->ledger.miningCredit(player,asset,entry.getValue().paid(),entry.getValue().due(),
                            supply==null?null:supply.circulating(), payoutQuote(world,asset)));
                    results.put(entry.getKey(),new Result(amount,null));
                }catch(java.io.IOException|RuntimeException failure){
                    results.put(entry.getKey(),new Result(null,failure));
                }
            }
            return java.util.Map.copyOf(results);
        });
    }

    private static BigDecimal payoutQuote(WorldEconomy world,MarketAsset asset){
        var quote=world.markets.quote(asset,java.time.Instant.now());
        return quote==null?null:quote.price();
    }

    public static CompletableFuture<BigDecimal> credit(MinecraftServer server, UUID player,
                                                       String symbol, BigDecimal paid, BigDecimal due) {
        var world = EconomyLifecycle.get(server);
        if (world == null) return CompletableFuture.failedFuture(new IllegalStateException("Exchange offline"));
        MarketAsset asset = MarketAsset.valueOf(symbol);
        return world.submit(ledger -> {
            var marketSupply = world.markets.supply(asset);
            return postIfEnabled(()->ledger.miningCredit(player, asset, paid, due, marketSupply == null ? null : marketSupply.circulating(), payoutQuote(world,asset)));
        });
    }
}

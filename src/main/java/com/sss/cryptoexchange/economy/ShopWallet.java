package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CompletionException;
import net.minecraft.server.MinecraftServer;

/** Typed shop receipts on the same in-game USDT ledger. */
public final class ShopWallet {
    public enum Credit{APPLIED,REJECTED,RETRY}
    public enum Debit{APPLIED,REJECTED,RETRY}
    public enum ReceiptKind{PURCHASE,SALE,STUDY}
    public enum ReceiptState{APPLIED,ABSENT,CONFLICT,UNAVAILABLE}
    public enum MarketDebit{NEW,ALREADY,REJECTED,RETRY,CONFLICT}
    private ShopWallet(){}

    public static com.sss.cryptoeconomy.ShopHistory.Stamp recentHistoryStamp(MinecraftServer server,UUID receipt){
        var world=EconomyLifecycle.get(server);
        var ledger=world==null?null:world.ledgerIfReady();
        return ledger==null?null:ledger.recentShopStamp(receipt);
    }

    public static java.util.concurrent.CompletableFuture<com.sss.cryptoeconomy.ShopHistory.Stamp> verifyHistoryStamp(
            MinecraftServer server,UUID owner,UUID receipt){
        var world=EconomyLifecycle.get(server);
        if(world==null)return java.util.concurrent.CompletableFuture.completedFuture(null);
        return world.submit(ledger->ledger.verifiedShopStamp(owner,receipt)).exceptionally(error->null);
    }

    public static java.util.concurrent.CompletableFuture<com.sss.cryptoeconomy.ShopHistory.Result> historyAsync(
            MinecraftServer server,UUID owner,com.sss.cryptoeconomy.ShopHistory.Snapshot details){
        var world=EconomyLifecycle.get(server);
        if(world==null)return java.util.concurrent.CompletableFuture.completedFuture(null);
        return world.submit(ledger->ledger.shopItemHistory(owner,details)).exceptionally(error->null);
    }

    public static UUID purchaseReceipt(UUID player,UUID session,int sequence){
        return UUID.nameUUIDFromBytes(("crypto_economy:shop-purchase:"+player+":"+session+":"+sequence)
                .getBytes(StandardCharsets.UTF_8));
    }

    public static UUID studyReceipt(UUID player,UUID session,int sequence){
        return UUID.nameUUIDFromBytes(("crypto_economy:shop-study:"+player+":"+session+":"+sequence)
                .getBytes(StandardCharsets.UTF_8));
    }

    public static java.util.concurrent.CompletableFuture<ReceiptState> receiptStatusAsync(
            MinecraftServer server,UUID owner,UUID receipt,ReceiptKind kind,BigInteger cents){
        if(server==null||owner==null||receipt==null||kind==null||cents==null||cents.signum()<=0)
            return java.util.concurrent.CompletableFuture.completedFuture(ReceiptState.CONFLICT);
        WorldEconomy world=EconomyLifecycle.get(server);
        if(world==null)return java.util.concurrent.CompletableFuture.completedFuture(ReceiptState.UNAVAILABLE);
        return world.submit(ledger->ledger.shopReceiptState(owner,receipt,kind,new BigDecimal(cents,2)))
                .exceptionally(error->ReceiptState.UNAVAILABLE);
    }

    /** NEW is the only result that permits fresh delivery; this never turns an old debit into a new one. */
    public static java.util.concurrent.CompletableFuture<MarketDebit> marketDebitOnceAsync(
            MinecraftServer server,UUID owner,UUID session,int sequence,BigInteger cents){
        return debitOnceAsync(server,owner,session,sequence,cents,ReceiptKind.PURCHASE);
    }
    public static java.util.concurrent.CompletableFuture<MarketDebit> marketDebitOnceAsync(
            MinecraftServer server,UUID owner,UUID session,int sequence,BigInteger cents,UUID team){
        if(server==null||owner==null||session==null||sequence<1||cents==null||cents.signum()<=0||!server.isSameThread())
            return java.util.concurrent.CompletableFuture.completedFuture(MarketDebit.REJECTED);
        var world=EconomyLifecycle.get(server);
        if(world==null)return java.util.concurrent.CompletableFuture.completedFuture(MarketDebit.RETRY);
        UUID receipt=purchaseReceipt(owner,session,sequence);
        if(!TeamWallet.routingAvailable(server))return java.util.concurrent.CompletableFuture.completedFuture(MarketDebit.RETRY);
        boolean active=java.util.Objects.equals(team,TeamWallet.activeShopTeam(server,owner));
        return world.submit(ledger->{
            var prior=ledger.shopReceiptState(owner,receipt,ReceiptKind.PURCHASE,new BigDecimal(cents,2));
            if(prior==ReceiptState.APPLIED)return MarketDebit.ALREADY;
            if(prior!=ReceiptState.ABSENT)return MarketDebit.CONFLICT;
            return active?ledger.shopDebitOnce(owner,receipt,ReceiptKind.PURCHASE,new BigDecimal(cents,2),team):MarketDebit.REJECTED;
        }).exceptionally(error->MarketDebit.RETRY);
    }
    public static java.util.concurrent.CompletableFuture<MarketDebit> studyDebitOnceAsync(
            MinecraftServer server,UUID owner,UUID session,int sequence,BigInteger cents){
        return debitOnceAsync(server,owner,session,sequence,cents,ReceiptKind.STUDY);
    }
    /** Direct laptop shop only. Block interfaces call the personal debit API above. */
    public static java.util.concurrent.CompletableFuture<MarketDebit> laptopDebitOnceAsync(
            MinecraftServer server,UUID owner,UUID session,int sequence,BigInteger cents,boolean study){
        if(server==null||owner==null||session==null||sequence<1||cents==null||cents.signum()<=0||!server.isSameThread())
            return java.util.concurrent.CompletableFuture.completedFuture(MarketDebit.REJECTED);
        var world=EconomyLifecycle.get(server);
        if(world==null)return java.util.concurrent.CompletableFuture.completedFuture(MarketDebit.RETRY);
        if(!TeamWallet.routingAvailable(server))return java.util.concurrent.CompletableFuture.completedFuture(MarketDebit.RETRY);
        UUID team=TeamWallet.activeShopTeam(server,owner);
        ReceiptKind kind=study?ReceiptKind.STUDY:ReceiptKind.PURCHASE;
        UUID receipt=study?studyReceipt(owner,session,sequence):purchaseReceipt(owner,session,sequence);
        return world.submit(ledger->ledger.shopDebitOnce(owner,receipt,kind,new BigDecimal(cents,2),team))
                .exceptionally(error->MarketDebit.RETRY);
    }

    private static java.util.concurrent.CompletableFuture<MarketDebit> debitOnceAsync(
            MinecraftServer server,UUID owner,UUID session,int sequence,BigInteger cents,ReceiptKind kind){
        if(server==null||owner==null||session==null||sequence<1||cents==null||cents.signum()<=0)
            return java.util.concurrent.CompletableFuture.completedFuture(MarketDebit.REJECTED);
        WorldEconomy world=EconomyLifecycle.get(server);
        if(world==null)return java.util.concurrent.CompletableFuture.completedFuture(MarketDebit.RETRY);
        UUID receipt=kind==ReceiptKind.STUDY?studyReceipt(owner,session,sequence):purchaseReceipt(owner,session,sequence);
        return world.submit(ledger->ledger.shopDebitOnce(owner,receipt,kind,new BigDecimal(cents,2)))
                .exceptionally(error->MarketDebit.RETRY);
    }

    public static UUID saleReceipt(UUID player,UUID operation){
        return UUID.nameUUIDFromBytes(("crypto_economy:shop-sale:"+player+":"+operation)
                .getBytes(StandardCharsets.UTF_8));
    }

    public static boolean debit(MinecraftServer server,UUID player,UUID session,int sequence,BigInteger cents){
        return debitAsync(server,player,session,sequence,cents).join()==Debit.APPLIED;
    }

    public static java.util.concurrent.CompletableFuture<Debit> debitAsync(MinecraftServer server,UUID player,
                                                                          UUID session,int sequence,BigInteger cents){
        if(server==null||player==null||session==null||sequence<1||cents==null||cents.signum()<=0)
            return java.util.concurrent.CompletableFuture.completedFuture(Debit.REJECTED);
        WorldEconomy world=EconomyLifecycle.get(server);
        if(world==null)return java.util.concurrent.CompletableFuture.completedFuture(Debit.RETRY);
        UUID receipt=purchaseReceipt(player,session,sequence);
        return world.submit(ledger->{
            try {
                ledger.shopPurchase(receipt,player,new BigDecimal(cents,2));
                return Debit.APPLIED;
            }catch(IllegalArgumentException rejected){return Debit.REJECTED;}
        }).exceptionally(unavailable->Debit.RETRY);
    }

    /** Read-only budget fallback; the eventual purchase still validates the debit itself. */
    public static java.util.concurrent.CompletableFuture<BigInteger> availableCents(MinecraftServer server,UUID player){
        var world=EconomyLifecycle.get(server);
        var unavailable=BigInteger.valueOf(-1);
        if(world==null)return java.util.concurrent.CompletableFuture.completedFuture(unavailable);
        return TeamWallet.shopBalanceAsync(server,player).thenApply(value->value==null?unavailable:value.movePointRight(2).toBigInteger())
                .exceptionally(error->unavailable);
    }

    public static boolean debitStudy(MinecraftServer server,UUID player,UUID session,int sequence,BigInteger cents){
        if(server==null||player==null||session==null||sequence<1||cents==null||cents.signum()<=0)return false;
        WorldEconomy world=EconomyLifecycle.get(server);
        if(world==null)return false;
        UUID receipt=studyReceipt(player,session,sequence);
        try{
            world.submit(ledger->{
                ledger.gameWallet(receipt,player,new BigDecimal(cents,2),BigDecimal.ZERO);
                return null;
            }).join();
            return true;
        }catch(CompletionException rejected){
            return false;
        }
    }

    public static Credit credit(MinecraftServer server,UUID player,UUID operation,BigInteger cents){
        return creditAsync(server,player,operation,cents).join();
    }

    /** Market intake must not wait on disk/ledger I/O on the game thread. */
    public static java.util.concurrent.CompletableFuture<Credit> creditAsync(MinecraftServer server,UUID player,
                                                                            UUID operation,BigInteger cents){
        if(server==null||player==null||operation==null||cents==null||cents.signum()<=0)return java.util.concurrent.CompletableFuture.completedFuture(Credit.REJECTED);
        BigDecimal value=new BigDecimal(cents,2);
        if(value.compareTo(ExchangeRates.MAX_USDT)>0)return java.util.concurrent.CompletableFuture.completedFuture(Credit.REJECTED);
        WorldEconomy world=EconomyLifecycle.get(server);
        if(world==null)return java.util.concurrent.CompletableFuture.completedFuture(Credit.RETRY);
        UUID receipt=saleReceipt(player,operation);
        return world.submit(ledger->{
            boolean legacy=ledger.hasLegacyShopSale(receipt,player,value);
            try{
                ledger.shopSale(receipt,player,value);
                return Credit.APPLIED;
            }catch(IllegalArgumentException rejected){
                // A legacy payment already funded the wallet; never return its reserved items.
                return legacy?Credit.RETRY:Credit.REJECTED;
            }
        }).exceptionally(unavailable->Credit.RETRY);
    }
    public enum ReservedCredit{APPLIED,FULL,HOLD,RETRY}

    /** Proven player escrow only. Full balance is not a settlement conflict; keep that same reserve. */
    public static java.util.concurrent.CompletableFuture<ReservedCredit> creditReservedAsync(
            MinecraftServer server,UUID owner,UUID operation,BigInteger cents){
        if(server==null||owner==null||operation==null||cents==null||cents.signum()<=0
                ||cents.compareTo(ExchangeRates.MAX_USDT.movePointRight(2).toBigIntegerExact())>0)
            return java.util.concurrent.CompletableFuture.completedFuture(ReservedCredit.HOLD);
        var world=EconomyLifecycle.get(server);
        if(world==null)return java.util.concurrent.CompletableFuture.completedFuture(ReservedCredit.RETRY);
        return world.submit(ledger->settleReserved(ledger,owner,saleReceipt(owner,operation),cents))
                .exceptionally(error->ReservedCredit.RETRY);
    }

    /** The sealed inventory escrow carries the original account. Never consult current membership on retries. */
    public static java.util.concurrent.CompletableFuture<ReservedCredit> creditReservedAsync(
            MinecraftServer server,UUID owner,UUID operation,BigInteger cents,UUID team){
        if(server==null||owner==null||operation==null||cents==null||cents.signum()<=0
                ||cents.compareTo(ExchangeRates.MAX_USDT.movePointRight(2).toBigIntegerExact())>0)
            return java.util.concurrent.CompletableFuture.completedFuture(ReservedCredit.HOLD);
        var world=EconomyLifecycle.get(server);
        if(world==null)return java.util.concurrent.CompletableFuture.completedFuture(ReservedCredit.RETRY);
        return world.submit(ledger->settleReserved(ledger,owner,saleReceipt(owner,operation),cents,team))
                .exceptionally(error->ReservedCredit.RETRY);
    }

    static ReservedCredit settleReserved(UsdtLedger ledger,UUID owner,UUID ticket,BigInteger cents)throws java.io.IOException{
        return settleReserved(ledger,owner,ticket,cents,null);
    }

    static ReservedCredit settleReserved(UsdtLedger ledger,UUID owner,UUID ticket,BigInteger cents,UUID team)throws java.io.IOException{
        if(owner==null||ticket==null||cents==null||cents.signum()<=0)return ReservedCredit.HOLD;
        BigDecimal value=new BigDecimal(cents,2);
        if(value.compareTo(ExchangeRates.MAX_USDT)>0)return ReservedCredit.HOLD;
        synchronized(ledger){
            if(!java.util.Objects.equals(ledger.teamSaleAccount(ticket),team))return ReservedCredit.HOLD;
            switch(ledger.shopReceiptState(owner,ticket,ReceiptKind.SALE,value)){
                case APPLIED -> {return ReservedCredit.APPLIED;}
                case CONFLICT -> {return ReservedCredit.HOLD;}
                case UNAVAILABLE -> {return ReservedCredit.RETRY;}
                case ABSENT -> { }
            }
            if(team!=null){
                try{ledger.teamShopSale(owner,team,ticket,value);return ReservedCredit.APPLIED;}
                catch(IllegalArgumentException rejected){return ReservedCredit.HOLD;}
            }
            if(ledger.balance(owner).available().add(value).compareTo(ExchangeRates.MAX_USDT)>0)
                return ReservedCredit.FULL;
            try{ledger.shopSale(ticket,owner,value);return ReservedCredit.APPLIED;}
            catch(IllegalArgumentException rejected){return ReservedCredit.HOLD;}
        }
    }

    public record CreditRequest(UUID operation,BigInteger cents){}

    /** One worker submission, but each intake lane retains its own idempotent wallet receipt. */
    public static java.util.concurrent.CompletableFuture<java.util.List<Credit>> creditBatchAsync(
            MinecraftServer server,UUID player,java.util.List<CreditRequest> requests){
        var batch=java.util.List.copyOf(requests);
        var retry=java.util.Collections.nCopies(batch.size(),Credit.RETRY);
        var world=EconomyLifecycle.get(server);
        if(world==null)return java.util.concurrent.CompletableFuture.completedFuture(retry);
        return world.<java.util.List<Credit>>submit(ledger->{
            var results=new java.util.ArrayList<Credit>(batch.size());
            for(var request:batch){
                BigDecimal value=new BigDecimal(request.cents(),2);
                if(value.signum()<=0||value.compareTo(ExchangeRates.MAX_USDT)>0){
                    results.add(Credit.REJECTED);
                    continue;
                }
                UUID receipt=saleReceipt(player,request.operation());
                boolean legacy=ledger.hasLegacyShopSale(receipt,player,value);
                try{
                    ledger.shopSale(receipt,player,value);
                    results.add(Credit.APPLIED);
                }catch(IllegalArgumentException rejected){
                    results.add(legacy?Credit.RETRY:Credit.REJECTED);
                }
            }
            return java.util.List.copyOf(results);
        }).exceptionally(unavailable->retry);
    }

}

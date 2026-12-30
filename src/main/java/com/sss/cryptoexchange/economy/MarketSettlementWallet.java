package com.sss.cryptoexchange.economy;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.MinecraftServer;

/** Market block escrow is in chunk NBT, not in the ledger. A saved reservation does not
 * prove that a neighbouring hopper's independent source debit reached disk. */
public final class MarketSettlementWallet {
    public enum Credit { SETTLED, RETIRED, REJECTED, RETRY, HOLD }
    public record Sale(UUID operation, BigInteger cents, boolean restored,UUID fundingTeam) {
        public Sale(UUID operation,BigInteger cents,boolean restored){this(operation,cents,restored,null);}
    }
    private MarketSettlementWallet(){}

    static Credit settle(UsdtLedger ledger,UUID owner,Sale request) throws IOException {
        var value=new BigDecimal(request.cents(),2);
        var receipt=ShopWallet.saleReceipt(owner,request.operation());
        synchronized(ledger){
            var prior=ledger.shopReceiptState(owner,receipt,ShopWallet.ReceiptKind.SALE,value);
            if(prior==ShopWallet.ReceiptState.UNAVAILABLE)return Credit.RETRY;
            if(prior==ShopWallet.ReceiptState.CONFLICT)return Credit.HOLD;
            if(prior==ShopWallet.ReceiptState.APPLIED){
                if(!java.util.Objects.equals(ledger.receiptFunding(owner,receipt),request.fundingTeam()))return Credit.HOLD;
                // Only an already-persisted reservation may be retired without payment.
                // A fresh stack against an old receipt means a checkpoint disagreement.
                if(!request.restored())return Credit.HOLD;
                if(ledger.hasLegacyShopSale(receipt,owner,value)){
                    // A legacy payment already exists. This idempotent SHOP classification
                    // only labels it; UsdtLedger does not change the balance.
                    try{ledger.shopSale(receipt,owner,value);}
                    catch(IllegalArgumentException conflictingMarker){return Credit.HOLD;}
                }
                return Credit.RETIRED;
            }
            if(request.restored())return Credit.HOLD;
            if(value.signum()<=0||value.compareTo(ExchangeRates.MAX_USDT)>0)return Credit.REJECTED;
            try{
                if(request.fundingTeam()!=null){
                    if(!request.fundingTeam().equals(ledger.teamSaleAccount(receipt)))return Credit.HOLD;
                    ledger.teamShopSale(owner,request.fundingTeam(),receipt,value);
                }else {
                    if(ledger.teamSaleAccount(receipt)!=null)return Credit.HOLD;
                    ledger.shopSale(receipt,owner,value);
                }
                return Credit.SETTLED;
            }catch(IllegalArgumentException denied){return request.fundingTeam()==null?Credit.REJECTED:Credit.HOLD;}
        }
    }

    public static CompletableFuture<Credit> credit(MinecraftServer server,UUID owner,Sale sale){
        var world=EconomyLifecycle.get(server);
        if(world==null)return CompletableFuture.completedFuture(Credit.RETRY);
        return world.submit(ledger->settle(ledger,owner,sale)).exceptionally(error->Credit.RETRY);
    }

    public static CompletableFuture<List<Credit>> creditBatch(MinecraftServer server,UUID owner,List<Sale> requests){
        var batch=List.copyOf(requests);
        var retry=Collections.nCopies(batch.size(),Credit.RETRY);
        var world=EconomyLifecycle.get(server);
        if(world==null)return CompletableFuture.completedFuture(retry);
        return world.submit(ledger->settleBatch(ledger,owner,batch)).exceptionally(error->retry);
    }

    static List<Credit> settleBatch(UsdtLedger ledger,UUID owner,List<Sale> batch){
        var results=new ArrayList<Credit>(batch.size());
        for(var request:batch){
            try{results.add(settle(ledger,owner,request));}
            catch(IOException|IllegalStateException unavailable){
                // On an unavailable journal do not visit any more lanes or discard the prefix.
                while(results.size()<batch.size())results.add(Credit.RETRY);
                break;
            }
        }
        return List.copyOf(results);
    }
}

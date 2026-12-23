package com.sss.cryptoexchange.economy;

import java.nio.file.Files;
import java.math.BigInteger;
import java.math.BigDecimal;
import java.util.UUID;

/** Ordinary settlement/rehydration contracts against a real, temporary USDT journal. */
public final class MarketSettlementRecoveryTest {
    private static void check(boolean yes,String note){if(!yes)throw new AssertionError(note);}
    private static MarketSettlementWallet.Sale sale(UUID op,int cents,boolean restored){
        return new MarketSettlementWallet.Sale(op,BigInteger.valueOf(cents),restored);
    }
    public static void main(String[] args) throws Exception {
        var dir=Files.createTempDirectory("market-escrow-recovery-");
        var path=dir.resolve("wallet.journal");
        var owner=UUID.randomUUID();
        var fresh=UUID.randomUUID();var other=UUID.randomUUID();var legacy=UUID.randomUUID();
        var noReceipt=UUID.randomUUID();var wrong=UUID.randomUUID();
        try{
            try(var ledger=new UsdtLedger(path)){
                check(MarketSettlementWallet.settle(ledger,owner,sale(fresh,1,false))==MarketSettlementWallet.Credit.SETTLED,"fresh 1 cent sale");
                check(MarketSettlementWallet.settle(ledger,owner,sale(other,1200456,false))==MarketSettlementWallet.Credit.SETTLED,"independent lane and large sale");
                ledger.gameWallet(ShopWallet.saleReceipt(owner,legacy),owner,BigDecimal.ZERO,new BigDecimal("2"));
                ledger.shopPurchase(ShopWallet.saleReceipt(owner,wrong),owner,new BigDecimal("1"));
                check(ledger.balance(owner).available().compareTo(new BigDecimal("12005.57"))==0,"amount before reopening");
            }
            try(var ledger=new UsdtLedger(path)){
                check(MarketSettlementWallet.settle(ledger,owner,sale(fresh,1,true))==MarketSettlementWallet.Credit.RETIRED,"existing paid escrow only retired");
                check(MarketSettlementWallet.settle(ledger,owner,sale(fresh,1,false))==MarketSettlementWallet.Credit.HOLD,"fresh intake cannot consume old receipt");
                check(MarketSettlementWallet.settle(ledger,owner,sale(fresh,2,true))==MarketSettlementWallet.Credit.HOLD,"wrong amount held");
                check(MarketSettlementWallet.settle(ledger,owner,sale(noReceipt,32,true))==MarketSettlementWallet.Credit.HOLD,"no proof of external persisted source removal");
                check(ledger.shopReceiptState(owner,ShopWallet.saleReceipt(owner,noReceipt),ShopWallet.ReceiptKind.SALE,new BigDecimal(".32"))==ShopWallet.ReceiptState.ABSENT,"no credit-on-hold");
                check(MarketSettlementWallet.settle(ledger,owner,sale(wrong,100,true))==MarketSettlementWallet.Credit.HOLD,"wrong operation type");
                check(MarketSettlementWallet.settle(ledger,owner,sale(legacy,200,false))==MarketSettlementWallet.Credit.HOLD,"unrelated new intake never reclassifies a legacy payment");
                for(var range:ledger.shopTotals(owner))check(range.received().compareTo(new BigDecimal("12004.57"))==0,"legacy unclassified before retirement");
                for(int n=0;n<2;n++)
                    check(MarketSettlementWallet.settle(ledger,owner,sale(legacy,200,true))==MarketSettlementWallet.Credit.RETIRED,"old exact sale retired");
                for(var range:ledger.shopTotals(owner))check(range.received().compareTo(new BigDecimal("12006.57"))==0,"exactly one legacy classification");
                check(MarketSettlementWallet.settle(ledger,owner,sale(other,1200456,true))==MarketSettlementWallet.Credit.RETIRED,"other persisted lane independent");
                check(ledger.balance(owner).available().compareTo(new BigDecimal("12005.57"))==0,"no recovery mutations");
            }
            // Close the real temporary journal exactly between two independent lanes.
            // No fake wallet or simulated credit results: reopen and check every receipt.
            UUID prefix=UUID.randomUUID(),tail=UUID.randomUUID(),last=UUID.randomUUID();
            var interrupted=new UsdtLedger(path);boolean[] closed={false};
            try{
                var rows=new java.util.AbstractList<MarketSettlementWallet.Sale>(){
                    @Override public int size(){return 3;}
                    @Override public MarketSettlementWallet.Sale get(int i){
                        if(i==1&&!closed[0]){
                            try{interrupted.close();closed[0]=true;}
                            catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
                        }
                        return sale(switch(i){case 0->prefix;case 1->tail;case 2->last;default->throw new IndexOutOfBoundsException();},1,false);
                    }
                };
                var states=MarketSettlementWallet.settleBatch(interrupted,owner,rows);
                check(states.equals(java.util.List.of(MarketSettlementWallet.Credit.SETTLED,MarketSettlementWallet.Credit.RETRY,MarketSettlementWallet.Credit.RETRY)),
                        "confirmed batch prefix kept after journal unavailability");
            }finally{if(!closed[0])interrupted.close();}
            try(var ledger=new UsdtLedger(path)){
                check(ledger.balance(owner).available().compareTo(new BigDecimal("12005.58"))==0,"only confirmed prefix changed balance");
                for(var range:ledger.shopTotals(owner))check(range.received().compareTo(new BigDecimal("12006.58"))==0,"legacy classification survived reopen");
                for(var op:java.util.List.of(prefix,tail,last)){
                    var state=ledger.shopReceiptState(owner,ShopWallet.saleReceipt(owner,op),ShopWallet.ReceiptKind.SALE,new BigDecimal(".01"));
                    check(state==(op.equals(prefix)?ShopWallet.ReceiptState.APPLIED:ShopWallet.ReceiptState.ABSENT),"reopened batch receipt");
                }
            }
        }finally{Files.deleteIfExists(path);Files.deleteIfExists(dir);}
        System.out.println("Market escrow: fresh settlement, restart, typed receipts, independent lanes and quarantine passed.");
    }
}

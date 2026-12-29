package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

public final class ShopReceiptRecoveryTest {
    public static void main(String[] args) throws Exception {
        Path dir=Files.createTempDirectory("shop-receipt-verification-");
        Path path=dir.resolve("wallet.journal");
        UUID owner=UUID.randomUUID(),other=UUID.randomUUID(),session=UUID.randomUUID();
        UUID buy=ShopWallet.purchaseReceipt(owner,session,1),study=ShopWallet.studyReceipt(owner,session,2),
                sale=ShopWallet.saleReceipt(owner,UUID.randomUUID());
        var amount=new BigDecimal("12.34");
        try {
            try(var ledger=new UsdtLedger(path)){
                ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.GIVE,owner,null,new BigDecimal("100"));
                check(ledger.shopReceiptState(owner,buy,ShopWallet.ReceiptKind.PURCHASE,amount)==ShopWallet.ReceiptState.ABSENT,"fresh exact lookup");
                check(ledger.shopDebitOnce(owner,buy,ShopWallet.ReceiptKind.PURCHASE,amount)==ShopWallet.MarketDebit.NEW,"fresh purchase");
                check(ledger.shopDebitOnce(owner,buy,ShopWallet.ReceiptKind.PURCHASE,amount)==ShopWallet.MarketDebit.ALREADY,"same purchase is not new delivery");
                check(ledger.shopDebitOnce(owner,buy,ShopWallet.ReceiptKind.PURCHASE,new BigDecimal("12.35"))==ShopWallet.MarketDebit.CONFLICT,"changed value conflict");
                check(ledger.shopReceiptState(other,buy,ShopWallet.ReceiptKind.PURCHASE,amount)==ShopWallet.ReceiptState.CONFLICT,"wrong owner");
                check(ledger.shopReceiptState(owner,buy,ShopWallet.ReceiptKind.STUDY,amount)==ShopWallet.ReceiptState.CONFLICT,"wrong type");
                check(ledger.shopDebitOnce(owner,study,ShopWallet.ReceiptKind.STUDY,amount)==ShopWallet.MarketDebit.NEW,"fresh study");
                check(ledger.shopDebitOnce(owner,study,ShopWallet.ReceiptKind.STUDY,amount)==ShopWallet.MarketDebit.ALREADY,"study repeat");
                ledger.shopSale(sale,owner,amount);
                check(ledger.shopReceiptState(owner,sale,ShopWallet.ReceiptKind.SALE,amount)==ShopWallet.ReceiptState.APPLIED,"typed sale");
                UUID legacy=ShopWallet.saleReceipt(owner,UUID.randomUUID());
                ledger.gameWallet(legacy,owner,BigDecimal.ZERO,amount);
                check(ledger.shopReceiptState(owner,legacy,ShopWallet.ReceiptKind.SALE,amount)==ShopWallet.ReceiptState.APPLIED,"exact legacy sale");
                // Legacy classification doesn't credit a second time.
                ledger.shopSale(legacy,owner,amount);
                var detail=new com.sss.cryptoeconomy.ShopHistory.Detail("minecraft:stone",3_000_000_000L);
                UUID unrelated=UUID.randomUUID();
                ledger.apply(unrelated,UsdtLedger.Operation.GIVE,other,null,amount);
                var candidates=java.util.Map.of(buy,detail,sale,detail,legacy,detail,study,detail,unrelated,detail,UUID.randomUUID(),detail);
                var snapshot=new com.sss.cryptoeconomy.ShopHistory.Snapshot(new com.sss.cryptoeconomy.ShopHistory.Result(java.util.List.of(),java.util.List.of(),false),-1,-1,candidates);
                var history=ledger.shopItemHistory(owner,snapshot);
                check(history.purchases().size()==1&&history.sales().size()==1,"Only committed attributed shop receipts");
                check(history.purchases().get(0).quantity().equals(java.math.BigInteger.valueOf(3_000_000_000L)),"Exact large quantity");
                check(history.purchases().get(0).cents().equals(java.math.BigInteger.valueOf(1234)),"Ledger amount, not current offer");
                check(history.sales().get(0).cents().equals(java.math.BigInteger.valueOf(2468)),"Legacy same-item sales sum exact ledger amounts");
                check(ledger.recentShopStamp(buy).owner().equals(owner)&&ledger.recentShopStamp(buy).purchase(),"Committed buy stamp");
                check(ledger.recentShopStamp(legacy)!=null&&!ledger.recentShopStamp(legacy).purchase(),"Classified legacy sale stamp");
                check(ledger.recentShopStamp(study)==null&&ledger.recentShopStamp(unrelated)==null,"Unrelated operations never enter shop stamp cache");
                check(ledger.shopItemHistory(other,snapshot).purchases().isEmpty()&&ledger.shopItemHistory(other,snapshot).sales().isEmpty(),"No other owner's shop history");
                check(ledger.balance(owner).available().compareTo(new BigDecimal("100"))==0,"exact balance");
                UUID rejected=ShopWallet.purchaseReceipt(owner,session,3);
                check(ledger.shopDebitOnce(owner,rejected,ShopWallet.ReceiptKind.PURCHASE,new BigDecimal("101"))==ShopWallet.MarketDebit.REJECTED,"insufficient funds");
                check(ledger.shopReceiptState(owner,rejected,ShopWallet.ReceiptKind.PURCHASE,new BigDecimal("101"))==ShopWallet.ReceiptState.ABSENT,"no failed receipt");
            }
            try(var ledger=new UsdtLedger(path)){
                check(ledger.shopDebitOnce(owner,buy,ShopWallet.ReceiptKind.PURCHASE,amount)==ShopWallet.MarketDebit.ALREADY,"reopen: no fresh debit or delivery");
                check(ledger.shopDebitOnce(owner,study,ShopWallet.ReceiptKind.STUDY,amount)==ShopWallet.MarketDebit.ALREADY,"reopen study");
                check(ledger.balance(owner).available().compareTo(new BigDecimal("100"))==0,"reopen balance");
            }
        }finally{Files.deleteIfExists(path);Files.deleteIfExists(dir);}
        System.out.println("Typed receipts: fresh, existing, conflicts, rejected, legacy and reopen passed.");
    }
    private static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);}
}

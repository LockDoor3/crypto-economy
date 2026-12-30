package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

/** Compile and run against the original Release 1.2.2 JAR first on the classpath. */
public final class LegacyJournalSeed {
    static UUID u(int n){return UUID.fromString(String.format("00000000-0000-4000-8000-%012d",n));}
    static BigDecimal d(String x){return new BigDecimal(x);}
    public static void main(String[] args)throws Exception{
        Path output=Path.of(args[0]);
        if(Files.exists(output))throw new IllegalArgumentException("Never overwrite existing ledger");
        System.out.println("Writer: "+UsdtLedger.class.getProtectionDomain().getCodeSource().getLocation());
        UUID a=u(1),b=u(2);
        try(var ledger=new UsdtLedger(output,Clock.fixed(Instant.parse("2026-12-29T00:00:00Z"),ZoneOffset.UTC))){
            ledger.apply(u(10),UsdtLedger.Operation.SET,a,null,d("1000"));
            ledger.apply(u(11),UsdtLedger.Operation.SET,b,null,d("200"));
            var buy=ShopWallet.purchaseReceipt(a,u(12),1);
            if(ledger.shopDebitOnce(a,buy,ShopWallet.ReceiptKind.PURCHASE,d("30"))!=ShopWallet.MarketDebit.NEW)
                throw new AssertionError("purchase not recorded");
            ledger.shopSale(ShopWallet.saleReceipt(a,u(13)),a,d("10"));
            ledger.spotTrade(u(14),a,MarketAsset.BTC,true,d("2"),d("10"),d("100"));
            ledger.saveSpotOrder(new SpotOrder(u(15),a,MarketAsset.BTC,SpotOrder.Kind.LIMIT,true,d("5"),d("10"),d("12")));
            ledger.openFuture(b,u(16),MarketAsset.ETH,FuturesPosition.Side.LONG,1,d("20"),d("100"));
            ledger.fundRealtyOrder(RealtyWallet.historyId(a,u(17)),a,u(17),d("10"));
            if(ledger.balance(a).available().compareTo(d("950"))!=0||ledger.freeUsdt(a).compareTo(d("800"))!=0||
               ledger.balance(b).available().compareTo(d("180"))!=0)throw new AssertionError("Unexpected old balance");
        }
    }
}

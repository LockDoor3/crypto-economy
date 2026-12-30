package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.UUID;

/** Exercises actual pre-Teams journal bytes generated with the stable 1.2.2 binary. */
public final class TeamLegacyJournalFixtureTest {
    static UUID u(int n){return UUID.fromString(String.format("00000000-0000-4000-8000-%012d",n));}
    static BigDecimal d(String x){return new BigDecimal(x);}
    static void eq(String expected,BigDecimal actual){must(d(expected).compareTo(actual)==0,expected+" != "+actual);}
    static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        byte[] fixture;
        try(var input=TeamLegacyJournalFixtureTest.class.getResourceAsStream("/team-legacy/release-1.2.2-ledger.bin")){
            if(input==null)throw new AssertionError("Missing genuine stable journal fixture");
            fixture=input.readAllBytes();
        }
        Path dir=Files.createTempDirectory("team-legacy-journal"),file=dir.resolve("ledger");
        UUID a=u(1),b=u(2),team=UUID.fromString("00000000-0000-8000-8000-000000000003");
        UUID buy=ShopWallet.purchaseReceipt(a,u(12),1),sale=ShopWallet.saleReceipt(a,u(13));
        UUID teamBuy=ShopWallet.purchaseReceipt(b,u(21),1),teamSale=ShopWallet.saleReceipt(b,u(22));
        Clock clock=Clock.fixed(Instant.parse("2026-12-29T00:00:01Z"),ZoneOffset.UTC);
        try{
            Files.write(file,fixture);
            try(var ledger=new UsdtLedger(file,clock)){
                eq("950",ledger.balance(a).available());eq("0",ledger.balance(a).pending());eq("800",ledger.freeUsdt(a));
                eq("180",ledger.balance(b).available());eq("2",ledger.spotBalance(a,MarketAsset.BTC));
                must(ledger.spotOrders(a).size()==1&&ledger.spotOrders(a).getFirst().id().equals(u(15)),"legacy limit");
                must(ledger.futuresPositions(b).size()==1&&ledger.futuresPositions(b).getFirst().id().equals(u(16)),"legacy futures");
                must(ledger.shopReceiptState(a,buy,ShopWallet.ReceiptKind.PURCHASE,d("30"))==ShopWallet.ReceiptState.APPLIED,"old purchase");
                must(ledger.shopReceiptState(a,sale,ShopWallet.ReceiptKind.SALE,d("10"))==ShopWallet.ReceiptState.APPLIED,"old sale");
                must(ledger.receiptFunding(a,buy)==null&&ledger.receiptFunding(a,sale)==null&&ledger.receiptFunding(b,u(16))==null,"legacy accounts personal");
                must(ledger.teamCanDisband(team),"new treasury has no old obligations");
                must(ledger.realtyOrderFeeState(a,u(17))!=RealtyWallet.FeeState.ABSENT,"legacy fee");
            }
            // Windows locks the file while the ledger is open; compare after close.
            must(Arrays.equals(fixture,Files.readAllBytes(file)),"legacy bytes rewritten on open");
            try(var ledger=new UsdtLedger(file,clock)){
                ledger.teamTransfer(u(20),a,team,false,d("100"));
                must(ledger.shopDebitOnce(b,teamBuy,ShopWallet.ReceiptKind.PURCHASE,d("30"),team)==ShopWallet.MarketDebit.NEW,"team purchase");
                // Legacy receipt retry while funded by team must not charge again.
                must(ledger.shopDebitOnce(a,buy,ShopWallet.ReceiptKind.PURCHASE,d("30"),team)==ShopWallet.MarketDebit.ALREADY,"legacy retry");
                ledger.teamPinSale(b,team,teamSale,d("10"));
                ledger.teamShopSale(b,team,teamSale,d("10"));
                eq("80",ledger.teamUsdt(team));eq("850",ledger.balance(a).available());eq("700",ledger.freeUsdt(a));
                ledger.processSpotOrders(MarketAsset.BTC,d("10"),d("100"));
                eq("7",ledger.spotBalance(a,MarketAsset.BTC));eq("800",ledger.balance(a).available());eq("700",ledger.freeUsdt(a));
                ledger.settleRealtyOrderFee(a,u(17),true);
                eq("700",ledger.balance(a).available());eq("700",ledger.freeUsdt(a));
                var close=ledger.closeFuture(b,u(16),d("110"),d("110"));
                must(close.fundingTeam()==null,"legacy future closes into original personal wallet");
                eq("22",close.amount());eq("202",ledger.balance(b).available());eq("80",ledger.teamUsdt(team));
                ledger.teamTransfer(u(23),b,team,true,d("40"));
            }
            must(Arrays.equals(fixture,Arrays.copyOf(Files.readAllBytes(file),fixture.length)),"stable prefix retained byte-for-byte");
            try(var ledger=new UsdtLedger(file,clock)){
                eq("700",ledger.balance(a).available());eq("242",ledger.balance(b).available());eq("40",ledger.teamUsdt(team));
                eq("7",ledger.spotBalance(a,MarketAsset.BTC));must(ledger.spotOrders(a).isEmpty()&&ledger.futuresPositions(b).isEmpty(),"old obligations settled");
                must(team.equals(ledger.receiptFunding(b,teamBuy))&&team.equals(ledger.receiptFunding(b,teamSale)),"team receipts pinned");
                must(ledger.shopReceiptState(a,buy,ShopWallet.ReceiptKind.PURCHASE,d("30"))==ShopWallet.ReceiptState.APPLIED,"old receipt survives new writes");
                eq("982",ledger.balance(a).available().add(ledger.balance(b).available()).add(ledger.teamUsdt(team)));
            }
        }finally{Files.deleteIfExists(file);Files.deleteIfExists(dir);}
        System.out.println("TeamLegacyJournalFixtureTest: genuine stable 1.2.2 records + Teams writes and exact conservation");
    }
}

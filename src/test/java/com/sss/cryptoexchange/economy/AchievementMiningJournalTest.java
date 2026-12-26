package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.UUID;

public final class AchievementMiningJournalTest {
    private static void eq(BigDecimal a,BigDecimal b){if(a.compareTo(b)!=0)throw new AssertionError(a+" != "+b);}
    private static void check(boolean b){if(!b)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        var dir=Files.createTempDirectory("achievement-mining-");
        var path=dir.resolve("ledger.dat");
        var player=UUID.randomUUID();var other=UUID.randomUUID();
        try{
            try(var ledger=new UsdtLedger(path)){
                ledger.miningCredit(player,MarketAsset.BTC,BigDecimal.ZERO,BigDecimal.ONE,BigDecimal.TEN);
                var legacy=ledger.miningAchievementTotals(player);
                check(legacy.receipts()==1&&legacy.partial());eq(legacy.valuedUsdt(),BigDecimal.ZERO);
                ledger.miningCredit(player,MarketAsset.BTC,BigDecimal.ONE,BigDecimal.ONE,BigDecimal.TEN,new BigDecimal("1234.125"));
                ledger.miningCredit(player,MarketAsset.BTC,BigDecimal.ONE,BigDecimal.ONE,BigDecimal.TEN,new BigDecimal("9999"));
                var totals=ledger.miningAchievementTotals(player);check(totals.receipts()==2&&totals.partial());
                eq(totals.valuedUsdt(),new BigDecimal("1234.125"));
                check(!ledger.ownsEntireSupply(player,MarketAsset.BTC,BigDecimal.TEN));
                check(ledger.ownsEntireSupply(player,MarketAsset.BTC,new BigDecimal("2")));
                check(!ledger.ownsEntireSupply(other,MarketAsset.BTC,new BigDecimal("2")));
            }
            try(var ledger=new UsdtLedger(path)){
                var totals=ledger.miningAchievementTotals(player);
                check(totals.receipts()==2&&totals.partial());eq(totals.valuedUsdt(),new BigDecimal("1234.125"));
                ledger.miningCredit(player,MarketAsset.BTC,BigDecimal.ONE,BigDecimal.ONE,BigDecimal.TEN,new BigDecimal("2222"));
                eq(ledger.miningAchievementTotals(player).valuedUsdt(),new BigDecimal("1234.125"));
                check(ledger.miningAchievementTotals(other).receipts()==0);
            }
        }finally{Files.delete(path);Files.delete(dir);}
        System.out.println("AchievementMiningJournalTest passed");
    }
}

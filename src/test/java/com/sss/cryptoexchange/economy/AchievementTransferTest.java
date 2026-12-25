package com.sss.cryptoexchange.economy;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.UUID;
public final class AchievementTransferTest {
 private static void eq(String amount,BigDecimal actual){if(actual.compareTo(new BigDecimal(amount))!=0)throw new AssertionError(amount+" != "+actual);}
 public static void main(String[] args)throws Exception{
    var dir=Files.createTempDirectory("ach-transfer-");var path=dir.resolve("ledger");
    UUID a=UUID.randomUUID(),b=UUID.randomUUID(),fee=UUID.randomUUID(),free=UUID.randomUUID(),coin=UUID.randomUUID();
    try{
       try(var l=new UsdtLedger(path)){
          l.apply(UUID.randomUUID(),UsdtLedger.Operation.SET,a,null,new BigDecimal("1000"));
          l.transfer(fee,a,"Alice",b,"Bob",null,new BigDecimal("100"),null,false);
          l.transfer(free,a,"Alice",b,"Bob",null,new BigDecimal("100"),null,true);
          eq("198",l.balance(b).available());eq("800",l.balance(a).available());
          if(l.transfer(free,a,"Alice",b,"Bob",null,new BigDecimal("100"),null,true))throw new AssertionError("duplicate transfer");
          l.miningCredit(a,MarketAsset.BTC,BigDecimal.ZERO,BigDecimal.TEN,new BigDecimal("100"));
          l.transfer(coin,a,"Alice",b,"Bob",MarketAsset.BTC,BigDecimal.ONE,BigDecimal.TEN,true);
          eq("1",l.spotBalance(b,MarketAsset.BTC));eq("9",l.spotBalance(a,MarketAsset.BTC));
       }
       try(var l=new UsdtLedger(path)){eq("198",l.balance(b).available());eq("1",l.spotBalance(b,MarketAsset.BTC));eq("9",l.spotBalance(a,MarketAsset.BTC));}
    }finally{Files.delete(path);Files.delete(dir);}
    System.out.println("AchievementTransferTest passed: default fee, zero fees for USDT/token, retry and replay");
 }
}

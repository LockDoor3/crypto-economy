package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;
import static com.sss.cryptoexchange.economy.MarketAsset.*;

public final class AchievementEconomyAuditTest {
    private static BigDecimal d(String x){return new BigDecimal(x);}
    private static int checks;
    private static void ok(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
    private static void eq(String expected,BigDecimal actual){ok(d(expected).compareTo(actual)==0,actual+" != "+expected);}
    private static void cents(String expected,BigInteger actual){ok(actual.equals(new BigInteger(expected)),actual+" != "+expected);}
    private static UUID id(){return UUID.randomUUID();}
    private static UUID miningId(String key){return UUID.nameUUIDFromBytes(("project_mining:"+key).getBytes(StandardCharsets.UTF_8));}
    private static void mined(UsdtLedger l,UUID owner,MarketAsset a,String paid,String qty,String quote)throws Exception{
        l.miningCredit(owner,a,d(paid),d(qty),d("100000000"),quote==null?null:d(quote));
    }
    private static void sell(UsdtLedger l,UUID p,MarketAsset a,String qty,String price)throws Exception{
        l.spotTrade(id(),p,a,false,d(qty),d(price),d("100000000"));
    }
    private static void logProfit(UsdtLedger l,UUID p,String profit){eq(profit,l.achievementTradingProfit(p));}
    private static void isolatedAndSupply()throws Exception{
        var dir=Files.createTempDirectory("ach-wallet-");var file=dir.resolve("ledger");
        UUID p=id(),q=id();
        try(var l=new UsdtLedger(file)){
            l.apply(id(),UsdtLedger.Operation.GIVE,p,null,d("99999999999999999999.999"));
            mined(l,p,BTC,"0","1","1234.125");mined(l,p,ETH,"0","1",null);
            var view=AchievementEconomyStats.snapshot(l,p,a->d("0.006"),a->null);
            cents("1",view.cryptoValue());cents("10000000000000000000001",view.wealth());cents("123412",view.miningUsdt());
            ok(view.trades()==0 && view.payouts()==2 && view.miningPartial(),"mining and admin grants are not trades");
            ok(!view.wholeCoin(),"unknown supply");
            cents("0",AchievementEconomyStats.snapshot(l,p,a->null,a->null).cryptoValue());
            cents("0",AchievementEconomyStats.snapshot(l,q,a->d("10"),a->null).wealth());
            cents("0",AchievementEconomyStats.snapshot(l,p,a->a==ETH?null:d("0.006"),a->null).cryptoValue());
            ok(!l.ownsEntireSupply(p,BTC,d("0"))&&!l.ownsEntireSupply(p,BTC,d("0.99")),"missing or lowered cap got whole supply");
            ok(!l.ownsEntireSupply(p,BTC,d("1.00000001")),"one unit still buyable");
            ok(l.ownsEntireSupply(p,BTC,d("1.000000009")),"subunit dust not tradable");
            ok(l.ownsEntireSupply(p,BTC,d("1")),"exact supply");
            l.setSpotLimit(id(),p,BTC,d("2"));
            l.reserveMining(q,BTC,d("1"),null);
            eq("0",l.availableSpotSupply(BTC,null));
            ok(!l.ownsEntireSupply(p,BTC,null),"reserved is not owned");
            mined(l,q,BTC,"0","1","777");
            ok(!l.ownsEntireSupply(p,BTC,null)&&!l.ownsEntireSupply(q,BTC,null),"multiple holders not whole supply");
            mined(l,q,BTC,"0","1","888");
            eq("777",l.miningAchievementTotals(q).valuedUsdt());logProfit(l,q,"0");
        }
        try(var l=new UsdtLedger(file)){
            var view=AchievementEconomyStats.snapshot(l,q,a->d("99999"),a->null);
            cents("77700",view.miningUsdt());cents("9999900",view.cryptoValue());ok(view.payouts()==1&&!view.miningPartial(),"replay/retry count");
        }finally{Files.delete(file);Files.delete(dir);}
    }
    private static void trading()throws Exception{
        var dir=Files.createTempDirectory("ach-trading-");var file=dir.resolve("ledger");UUID p=id(),q=id(),r=id();
        try(var l=new UsdtLedger(file)){
            l.apply(id(),UsdtLedger.Operation.GIVE,p,null,d("10000"));logProfit(l,p,"0");
            l.spotTrade(id(),p,BTC,true,d("2"),d("100"),d("10"));logProfit(l,p,"0");
            sell(l,p,BTC,"1","110");logProfit(l,p,"10");sell(l,p,BTC,"1","80");logProfit(l,p,"-10");
            var f=id();l.openFuture(p,f,BTC,FuturesPosition.Side.LONG,2,d("100"),d("100"));logProfit(l,p,"-10");
            l.closeFuture(p,f,d("115"),d("115"));logProfit(l,p,"20");
            var liquidated=id();l.openFuture(p,liquidated,BTC,FuturesPosition.Side.LONG,2,d("100"),d("100"));
            l.processFutures(BTC,()->d("1"),()->d("1"));logProfit(l,p,"-80");
            ok(l.stats(p).trades()==7,"spot/open/close/liquidate only");
            mined(l,q,ETH,"0","1","100");sell(l,q,ETH,"1","100");logProfit(l,q,"0");
            mined(l,q,ETH,"1","1","100");sell(l,q,ETH,"1","125");logProfit(l,q,"25");
            mined(l,q,BTC,"0","1",null);mined(l,q,BTC,"1","1","50");
            sell(l,q,BTC,"1","70");logProfit(l,q,"35");sell(l,q,BTC,"1","30");logProfit(l,q,"25");
            mined(l,q,ADA,"0","10","100");
            l.transfer(id(),q,"Mined",r,"Buyer",ADA,d("5"),d("100"),false);
            eq("4.9",l.spotBalance(r,ADA));logProfit(l,r,"0");logProfit(l,q,"25");
            sell(l,r,ADA,"4.9","100");logProfit(l,r,"0");sell(l,q,ADA,"5","110");logProfit(l,q,"75");
            var spotid=id();l.spotTrade(spotid,q,SOL,true,d("2"),d("100"),d("10"));
            l.spotTrade(spotid,q,SOL,true,d("2"),d("100"),d("10"));
            l.transfer(id(),q,"Mined",r,"Buyer",SOL,d("1"),d("100"),true);
            sell(l,r,SOL,"1","120");logProfit(l,r,"20");
        }
        try(var l=new UsdtLedger(file)){
            logProfit(l,p,"-80");logProfit(l,q,"75");logProfit(l,r,"20");
            var view=AchievementEconomyStats.snapshot(l,q,a->null,a->null);cents("7500",view.realized());
        }finally{Files.delete(file);Files.delete(dir);}
    }
    private static void oldIssuer()throws Exception{
        var dir=Files.createTempDirectory("ach-legacy-payout-");var file=dir.resolve("ledger");
        UUID p=id(),q=id(),issuer=miningId("issuer:"+p+":"+LTC);String key=p+":"+LTC+":0";
        try(var l=new UsdtLedger(file)){
            l.apply(id(),UsdtLedger.Operation.GIVE,issuer,null,d("10"));
            l.spotTrade(miningId(key+":issue"),issuer,LTC,true,d("1"),d("10"),d("10"));
            ok(l.miningAchievementTotals(p).receipts()==0,"issue without settlement");
            l.transferAsset(miningId(key+":send"),issuer,p,LTC,d("1"));
            ok(l.miningAchievementTotals(p).receipts()==1&&l.miningAchievementTotals(p).partial(),"historical pair");
            eq("0",l.miningAchievementTotals(p).valuedUsdt());ok(l.stats(p).trades()==0,"synthetic issue is not player's trade");
            mined(l,p,LTC,"0","1","978654");ok(l.miningAchievementTotals(p).receipts()==1,"legacy retry");
            sell(l,p,LTC,"1","100");logProfit(l,p,"0");
            mined(l,p,LTC,"1","1","111");
            l.transferAsset(id(),p,q,LTC,d("1"));
            ok(l.miningAchievementTotals(q).receipts()==0,"ordinary transfer is not mining");
            sell(l,q,LTC,"1","100");logProfit(l,q,"-11");
        }
        try(var l=new UsdtLedger(file)){
            var t=l.miningAchievementTotals(p);ok(t.receipts()==2&&t.partial(),"old+new across replay");eq("111",t.valuedUsdt());
            logProfit(l,p,"0");logProfit(l,q,"-11");
        }finally{Files.delete(file);Files.delete(dir);}
    }
    public static void main(String[] args)throws Exception{
        isolatedAndSupply();trading();oldIssuer();
        System.out.println("AchievementEconomyAuditTest: "+checks+" ledger and replay assertions passed");
    }
}

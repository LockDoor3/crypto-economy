package com.sss.cryptoexchange.economy;

import com.sss.cryptoeconomy.achievement.AchievementSupplyView;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.UUID;
import static com.sss.cryptoexchange.economy.MarketAsset.*;

public final class AchievementSupplyProgressTest {
    private static BigDecimal d(String x){return new BigDecimal(x);}
    private static UUID id(){return UUID.randomUUID();}
    private static void check(UsdtLedger ledger,UUID owner,java.util.function.Function<MarketAsset,BigDecimal> cap,
                              String symbol,int points,boolean known,boolean whole) {
        var snapshot=AchievementEconomyStats.snapshot(ledger,owner,a->null,cap);
        var expected=new AchievementSupplyView(symbol,points,known);
        if(!snapshot.supply().equals(expected)||snapshot.wholeCoin()!=whole)
            throw new AssertionError(snapshot+" expected "+expected+", whole="+whole);
    }
    public static void main(String[] args)throws Exception {
        var dir=Files.createTempDirectory("ach-supply-");var file=dir.resolve("ledger");
        UUID owner=id(),other=id();
        try(var ledger=new UsdtLedger(file)) {
            check(ledger,owner,a->null,"",0,false,false);
            check(ledger,owner,a->d("0"),"",0,false,false);
            check(ledger,owner,a->d("0.000000009"),"",0,false,false);
            check(ledger,owner,a->d("1"),"",0,true,false);
            ledger.miningCredit(owner,BTC,d("0"),d("1"),d("100000000"),d("1"));
            check(ledger,owner,a->null,"",0,false,false);
            check(ledger,owner,a->a==ETH?d("1"):null,"",0,false,false);
            check(ledger,owner,a->a==BTC?d("1000000"):null,"BTC",0,true,false);
            check(ledger,owner,a->a==BTC?d("3"):null,"BTC",3333,true,false);
            check(ledger,owner,a->a==BTC?d("1.00000001"):null,"BTC",9999,true,false);
            check(ledger,owner,a->a==BTC?d("1.000000009"):null,"BTC",10000,true,true);
            check(ledger,owner,a->a==BTC?d("0.9"):null,"BTC",9999,true,false);
            ledger.miningCredit(other,BTC,d("0"),d("1"),d("100000000"),d("1"));
            check(ledger,owner,a->a==BTC?d("1"):null,"BTC",9999,true,false);
            ledger.setSpotLimit(id(),owner,BTC,d("2"));
            check(ledger,owner,a->d("1"),"BTC",5000,true,false);
            check(ledger,other,a->null,"BTC",5000,true,false);
            ledger.miningCredit(owner,ETH,d("0"),d("2"),d("100000000"),d("1"));
            check(ledger,owner,a->a==ETH?d("3"):null,"ETH",6666,true,false);
            check(ledger,owner,a->a==ETH?d("2"):null,"ETH",10000,true,true);
            // Tie in displayed basis points: exact larger positive share selects ETH.
            ledger.setSpotLimit(id(),owner,BTC,d("1000000"));
            check(ledger,owner,a->a==ETH?d("999999"):null,"ETH",0,true,false);
        }finally{Files.delete(file);Files.delete(dir);}
        System.out.println("AchievementSupplyProgressTest passed");
    }
}

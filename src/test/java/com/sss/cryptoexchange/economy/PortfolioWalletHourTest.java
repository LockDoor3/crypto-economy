package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.Comparator;
import java.util.UUID;

public final class PortfolioWalletHourTest {
    public static void main(String[] args) throws Exception {
        var dir=Files.createTempDirectory("wallet-hour-test-");
        try{
            var subject=UUID.randomUUID();
            var snapshots=new PortfolioSnapshots(dir);
            for(int minute=1000;minute<=1080;minute++)
                snapshots.update(subject,minute*60_000L,BigDecimal.valueOf(minute),true,0);
            var hour=snapshots.update(subject,1080*60_000L,BigDecimal.ZERO,false,PortfolioSnapshots.WALLET_HOUR);
            if(hour.size()!=63||hour.get(2).time()!=1020*60_000L||hour.get(2).value().intValueExact()!=1020)
                throw new AssertionError("hour series should retain the full minute granularity");
            var day=snapshots.update(subject,1080*60_000L,BigDecimal.ZERO,false,1);
            if(day.size()!=81||day.get(0).time()!=1000*60_000L)
                throw new AssertionError("advanced daily series was changed");
            if(!snapshots.update(UUID.randomUUID(),1080*60_000L,BigDecimal.ZERO,false,PortfolioSnapshots.WALLET_HOUR).isEmpty())
                throw new AssertionError("a second account must never receive the first account's history");
        }finally{
            try(var paths=Files.walk(dir)){
                for(var path:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(path);
            }
        }
        System.out.println("Portfolio hour window retains whole-minute points, advanced history and account isolation.");
    }
}

package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.UUID;

/** A real journal with two actor subscriptions to one shared USDT balance. */
public final class TeamExchangeHudTest {
    private static BigDecimal d(String x){return new BigDecimal(x);}
    private static void must(boolean condition,String name){if(!condition)throw new AssertionError(name);}
    public static void main(String[] args)throws Exception{
        var dir=Files.createTempDirectory("team-hud-");var journal=dir.resolve("ledger");
        var a=UUID.randomUUID();var b=UUID.randomUUID();var random=UUID.randomUUID();
        var team=new UUID((random.getMostSignificantBits()&~0xF000L)|0x8000L,random.getLeastSignificantBits());
        var bindings=new HashMap<UUID,UUID>();bindings.put(a,team);bindings.put(b,team);
        var queue=new ArrayDeque<Runnable>();var aValues=new ArrayList<BigDecimal>();var bValues=new ArrayList<BigDecimal>();
        var feed=new WalletHudFeed(queue::add,bindings::get,()->true);
        Object ca=new Object(),cb=new Object();
        try{
            try(var ledger=new UsdtLedger(journal)){
                ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.SET,a,null,d("100"));
                ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.SET,b,null,d("20"));
                ledger.teamTransfer(UUID.randomUUID(),a,team,false,d("40"));
                feed.start(a,ca,aValues::add);feed.start(b,cb,bValues::add);
                feed.sampleAll(ledger);while(!queue.isEmpty())queue.remove().run();
                must(aValues.get(aValues.size()-1).compareTo(d("40"))==0&&bValues.get(bValues.size()-1).compareTo(d("40"))==0,"both see shared primary amount");
                ledger.teamTransfer(UUID.randomUUID(),a,team,false,d("10"));
                feed.sampleTeam(ledger,team);while(!queue.isEmpty())queue.remove().run();
                must(aValues.get(aValues.size()-1).compareTo(d("50"))==0&&bValues.get(bValues.size()-1).compareTo(d("50"))==0,"actor A changes view for actor B");
                ledger.teamTransfer(UUID.randomUUID(),a,team,false,d("10"));
                feed.sampleTeam(ledger,team);
                // B exits before queued team update is delivered.
                bindings.remove(b);while(!queue.isEmpty())queue.remove().run();
                must(bValues.get(bValues.size()-1).compareTo(d("50"))==0,"do not deliver revoked team value");
                feed.sampleAll(ledger);while(!queue.isEmpty())queue.remove().run();
                must(bValues.get(bValues.size()-1).compareTo(d("20"))==0,"B's personal balance restored");
                must(aValues.get(aValues.size()-1).compareTo(d("60"))==0,"A remains in team");
            }
            System.out.println("TeamExchangeHudTest 5 checks passed");
        }finally{Files.deleteIfExists(journal);Files.deleteIfExists(dir);}
    }
}

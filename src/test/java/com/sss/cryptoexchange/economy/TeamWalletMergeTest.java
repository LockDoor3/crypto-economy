package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;

/** Atomic membership auto-pooling across personal wallets, not a balance alias. */
public final class TeamWalletMergeTest {
    private static BigDecimal d(String x){return new BigDecimal(x);}
    private static UUID id(){return UUID.randomUUID();}
    private static UUID team(){var r=id();return new UUID((r.getMostSignificantBits()&~0xf000L)|0x8000L,r.getLeastSignificantBits());}
    private static void must(boolean condition,String name){if(!condition)throw new AssertionError(name);}
    private static void eq(BigDecimal expected,BigDecimal actual){must(expected.compareTo(actual)==0,expected+" != "+actual);}
    private static void eq(String expected,BigDecimal actual){eq(d(expected),actual);}
    public static void main(String[] args)throws Exception{
        Path dir=Files.createTempDirectory("team-merge"),file=dir.resolve("ledger");
        UUID a=id(),b=id(),c=id(),team=team(),transition=id(),zero=id(),next=id();
        var cap=ExchangeRates.MAX_USDT;
        var roster=new ArrayList<>(List.of(a,b,c));
        for(int i=3;i<32;i++)roster.add(id());
        try{
            try(var ledger=new UsdtLedger(file)){
                ledger.apply(id(),UsdtLedger.Operation.SET,a,null,cap);
                ledger.gameWallet(id(),a,d("0"),d("10.00000001"));
                ledger.apply(id(),UsdtLedger.Operation.SET,b,null,d("200.12345678"));
                var spot=id();
                ledger.saveSpotOrder(new SpotOrder(spot,b,MarketAsset.BTC,SpotOrder.Kind.LIMIT,true,d("5"),d("10"),d("12")));
                // A legacy EMC preparation is a hard preflight rejection; no partial pooling.
                var blocked=ledger.prepareExchange(id(),c,true,d("2"));
                must(!ledger.teamMergePreflight(team,roster),"prepared member blocks full batch");
                must(ledger.teamMerge(transition,team,roster)==TeamWallet.Result.REJECTED,"no partial commit");
                eq(cap,ledger.balance(a).available());eq("10.00000001",ledger.balance(a).pending());eq("0",ledger.teamUsdt(team));
                ledger.finishExchange(blocked,false);
                must(ledger.teamMergePreflight(team,roster),"preflight now safe");
            }
            long before=Files.size(file);
            try(var ledger=new UsdtLedger(file)){
                must(ledger.teamMerge(transition,team,roster)==TeamWallet.Result.APPLIED,"all 32 members in one journal entry");
                eq("0",ledger.balance(a).available());eq("0",ledger.balance(a).pending());
                eq("50",ledger.balance(b).available());eq("0",ledger.freeUsdt(b));
                eq(cap,ledger.fundedBalance(a,team).available());
                eq("160.12345679",ledger.fundedBalance(a,team).pending());
                eq("0",ledger.balance(c).available());
            }
            long after=Files.size(file);
            // Crash mid-write: a partial final journal record is discarded as an incomplete
            // tail. No member debit survives by itself; the durable transition retries.
            try(var channel=FileChannel.open(file,StandardOpenOption.WRITE)){channel.truncate(after-5);channel.force(true);}
            try(var ledger=new UsdtLedger(file)){
                eq(cap,ledger.balance(a).available());eq("200.12345678",ledger.balance(b).available());eq("0",ledger.teamUsdt(team));
            }
            must(Files.size(file)==before,"exact torn tail removed");
            try(var ledger=new UsdtLedger(file)){
                var start=new CountDownLatch(1);
                var errors=new AtomicReference<Throwable>();
                Runnable retry=()->{try{start.await();must(ledger.teamMerge(transition,team,roster)==TeamWallet.Result.APPLIED,"concurrent retry");}catch(Throwable ex){errors.set(ex);}};
                Thread one=new Thread(retry),two=new Thread(retry);one.start();two.start();start.countDown();one.join();two.join();
                if(errors.get()!=null)throw new AssertionError(errors.get());
                eq("160.12345679",ledger.fundedBalance(a,team).pending());
                must(ledger.teamMerge(transition,team,List.of(a,b))==TeamWallet.Result.CONFLICT,"different roster rejected");
            }
            // Crash after ledger commit, before clearing pending team intent. Reopen
            // and retry must not sweep new personal money under the old transition.
            try(var ledger=new UsdtLedger(file)){
                ledger.apply(id(),UsdtLedger.Operation.GIVE,a,null,d("3.00000001"));
                var reverse=new ArrayList<>(roster);java.util.Collections.reverse(reverse);
                must(ledger.teamMerge(transition,team,reverse)==TeamWallet.Result.APPLIED,"same roster exact retry");
                eq("3.00000001",ledger.balance(a).available());
                must(ledger.teamMerge(zero,team,List.of(c))==TeamWallet.Result.APPLIED,"zero-valued actor still records transition");
                ledger.apply(id(),UsdtLedger.Operation.GIVE,c,null,d("4.00000001"));
                must(ledger.teamMerge(zero,team,List.of(c))==TeamWallet.Result.APPLIED,"zero marker is idempotent");
                eq("4.00000001",ledger.balance(c).available());
                must(ledger.teamMerge(next,team,List.of(a,c))==TeamWallet.Result.APPLIED,"new enable/join transition pools fresh personal funds");
                eq("0",ledger.balance(a).available());eq("0",ledger.balance(c).available());
                eq("167.12345681",ledger.fundedBalance(b,team).pending());
                // Existing personal Spot settlement consumes only its originally reserved cash.
                ledger.processSpotOrders(MarketAsset.BTC,d("10"),d("100"));
                eq("0",ledger.balance(b).available());eq("5",ledger.spotBalance(b,MarketAsset.BTC));
                eq(cap,ledger.teamUsdt(team));eq("167.12345681",ledger.fundedBalance(b,team).pending());
            }
            try(var ledger=new UsdtLedger(file)){
                eq("167.12345681",ledger.fundedBalance(a,team).pending());
                eq("0",ledger.balance(a).available());eq("0",ledger.balance(b).available());
                eq("0",ledger.balance(c).available());eq("5",ledger.spotBalance(b,MarketAsset.BTC));
                eq(cap.add(d("167.12345681")),ledger.fundedBalance(a,team).available().add(ledger.fundedBalance(a,team).pending()));
            }
        }finally{Files.deleteIfExists(file);Files.deleteIfExists(dir);}
        System.out.println("TeamWalletMergeTest: 32-member atomic batch, exact precision and overflow, pinned reserves, torn-tail retry, zero and concurrent idempotency");
    }
}

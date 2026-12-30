package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import static com.sss.cryptoexchange.economy.MarketAsset.BTC;
import static com.sss.cryptoexchange.economy.MarketAsset.ETH;
import static com.sss.cryptoexchange.economy.UsdtLedger.Operation.SET;

public final class TeamExchangeFundingTest {
    private static BigDecimal d(String x){return new BigDecimal(x);}
    private static void must(boolean condition,String name){if(!condition)throw new AssertionError(name);}
    private static void amount(String expected,BigDecimal actual){must(d(expected).compareTo(actual)==0,expected+" != "+actual);}
    @FunctionalInterface interface Operation {void run()throws Exception;}
    private static void reject(Operation action)throws Exception{
        try{action.run();throw new AssertionError("Unexpected successful transaction");}
        catch(IllegalArgumentException expected){}
    }
    private static UUID team(){
        var x=UUID.randomUUID();
        return new UUID((x.getMostSignificantBits()&~0xF000L)|0x8000L,x.getLeastSignificantBits());
    }
    private static UUID id(){return UUID.randomUUID();}
    public static void main(String[] args)throws Exception{
        var dir=Files.createTempDirectory("team-exchange-");var file=dir.resolve("ledger");
        var a=id();var b=id();var team=team();var spot=id();var future=id();var sell=id();
        var legacy=id();
        try{
            try(var ledger=new UsdtLedger(file)){
                ledger.apply(id(),SET,a,null,d("150"));ledger.apply(id(),SET,b,null,d("30"));
                ledger.teamTransfer(id(),a,team,false,d("100"));
                ledger.spotTrade(id(),a,BTC,true,d("2"),d("10"),d("100"),team);
                amount("80",ledger.freeUsdt(b,team));amount("2",ledger.spotBalance(a,BTC));
                amount("0",ledger.spotBalance(b,BTC));amount("50",ledger.freeUsdt(a));
                ledger.spotTrade(id(),a,BTC,false,d("1"),d("15"),null,team);
                amount("95",ledger.freeUsdt(a,team));amount("1",ledger.spotBalance(a,BTC));
                var order=new SpotOrder(spot,b,BTC,SpotOrder.Kind.LIMIT,true,d("5"),d("10"),d("12"));
                ledger.saveSpotOrder(order,team);amount("45",ledger.freeUsdt(a,team));
                reject(()->ledger.saveSpotOrder(order,null));
                reject(()->ledger.spotTrade(id(),a,BTC,true,d("5"),d("10"),d("100"),team));
                ledger.saveFutureLimit(new FuturesBook.Limit(future,a,ETH,FuturesPosition.Side.LONG,1,d("20"),d("100")),team);
                amount("25",ledger.freeUsdt(b,team));
                reject(()->ledger.teamTransfer(id(),b,team,true,d("26")));
                reject(()->ledger.saveFutureLimit(new FuturesBook.Limit(future,a,ETH,FuturesPosition.Side.LONG,1,d("20"),d("100")),null));
                // Legacy personal position can be closed while a team is active, but cannot draw margin from the team.
                ledger.openFuture(b,legacy,ETH,FuturesPosition.Side.LONG,1,d("10"),d("100"));
                reject(()->ledger.addFutureMargin(b,legacy,d("5"),team));
                ledger.closeFuture(b,legacy,d("100"),d("100"));
                amount("30",ledger.freeUsdt(b));
            }
            try(var ledger=new UsdtLedger(file)){
                amount("25",ledger.freeUsdt(a,team));amount("50",ledger.freeUsdt(a));amount("30",ledger.freeUsdt(b));
                ledger.processSpotOrders(BTC,d("10"),d("100"));
                must(ledger.spotOrders(b).isEmpty(),"spot limit fills exactly once");
                amount("5",ledger.spotBalance(b,BTC));amount("25",ledger.freeUsdt(a,team));
                ledger.processFutures(ETH,()->d("100"),()->d("100"));
                must(ledger.futuresLimits(a).isEmpty()&&ledger.futuresPositions(a).size()==1,"future limit fills into pinned position");
                amount("25",ledger.freeUsdt(b,team));
                reject(()->ledger.addFutureMargin(a,future,d("5"),null));
                reject(()->ledger.increaseFuture(a,future,d("5"),d("101"),null));
                var close=ledger.closeFuture(a,future,d("110"),d("110"));
                must(team.equals(close.fundingTeam()),"closing after leaving pays original treasury");
                amount("22",close.amount());amount("47",ledger.freeUsdt(b,team));amount("50",ledger.freeUsdt(a));amount("30",ledger.freeUsdt(b));
                ledger.saveSpotOrder(new SpotOrder(sell,b,BTC,SpotOrder.Kind.LIMIT,false,d("5"),d("12"),d("10")),team);
                ledger.teamTransfer(id(),a,team,true,d("47"));
                amount("0",ledger.freeUsdt(a,team));must(!ledger.teamCanDisband(team),"unfunded pending team sell remains an obligation");
            }
            try(var ledger=new UsdtLedger(file)){
                must(!ledger.teamCanDisband(team),"pending sell survives restart");
                ledger.processSpotOrders(BTC,d("12"),d("100"));
                ledger.processSpotOrders(BTC,d("12"),d("100"));
                amount("60",ledger.freeUsdt(a,team));amount("0",ledger.spotBalance(b,BTC));
                amount("97",ledger.freeUsdt(a));amount("30",ledger.freeUsdt(b));
                ledger.teamTransfer(id(),a,team,true,d("60"));
                must(ledger.teamCanDisband(team),"only empty and fully settled treasury can disband");
                amount("157",ledger.freeUsdt(a));
            }
            concurrentSpend(dir.resolve("race"));
            System.out.println("Team exchange: shared spot, cross-member reserves, futures and spot pinned recovery, offline settlement and concurrent spend passed");
        }finally{
            Files.deleteIfExists(dir.resolve("race"));Files.deleteIfExists(file);Files.deleteIfExists(dir);
        }
    }

    private static void concurrentSpend(java.nio.file.Path file)throws Exception{
        var a=id();var b=id();var team=team();
        try(var ledger=new UsdtLedger(file)){
            ledger.apply(id(),SET,a,null,d("50"));ledger.teamTransfer(id(),a,team,false,d("50"));
            var start=new CountDownLatch(1);var success=new AtomicInteger();var rejects=new AtomicInteger();
            var errors=new java.util.concurrent.ConcurrentLinkedQueue<Throwable>();
            Runnable buy=()->{
                try{
                    start.await();
                    var actor=Thread.currentThread().getName().equals("a")?a:b;
                    ledger.spotTrade(id(),actor,BTC,true,d("4"),d("10"),d("100"),team);
                    success.incrementAndGet();
                }catch(IllegalArgumentException rejected){rejects.incrementAndGet();}
                catch(Throwable error){errors.add(error);}
            };
            var one=new Thread(buy,"a");var two=new Thread(buy,"b");one.start();two.start();start.countDown();one.join();two.join();
            must(errors.isEmpty()&&success.get()==1&&rejects.get()==1,"only one concurrent treasury debit can succeed");
            amount("10",ledger.freeUsdt(a,team));amount("4",ledger.serverSpotHoldings(BTC));
        }
    }
}

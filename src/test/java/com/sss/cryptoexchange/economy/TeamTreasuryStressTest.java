package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicIntegerArray;

/** Multi-member shared wallet contention, exact receipt replay and durable conservation.
 * Times are observations, not a hardware-independent performance threshold. */
public final class TeamTreasuryStressTest {
    private static BigDecimal d(String x){return new BigDecimal(x);}
    private static void must(boolean condition,String message){if(!condition)throw new AssertionError(message);}
    private static void eq(BigDecimal expected,BigDecimal actual,String message){
        must(expected.compareTo(actual)==0,message+": "+expected+" != "+actual);
    }
    private static UUID team(){
        var x=UUID.randomUUID();
        return new UUID((x.getMostSignificantBits()&~0xf000L)|0x8000L,x.getLeastSignificantBits());
    }
    public static void main(String[] args)throws Exception{
        int members=32,debitsPerMember=20,withdrawalsPerMember=16;
        var actors=new ArrayList<UUID>();for(int i=0;i<members;i++)actors.add(UUID.randomUUID());
        var team=team();var dir=Files.createTempDirectory("eco-team-contention-");var path=dir.resolve("ledger");
        var credited=new AtomicIntegerArray(members);
        long start=System.nanoTime();
        try{
            try(var ledger=new UsdtLedger(path)){
                for(UUID actor:actors){
                    ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.GIVE,actor,null,d("20"));
                    var id=UUID.randomUUID();
                    ledger.teamTransfer(id,actor,team,false,d("20"));
                    ledger.teamTransfer(id,actor,team,false,d("20"));
                }
                eq(d("640"),ledger.freeUsdt(actors.get(0),team),"All contributions exactly once");
                var pool=Executors.newFixedThreadPool(4);
                try{
                    List<Callable<Void>> spend=new ArrayList<>();
                    for(UUID actor:actors)spend.add(()->{
                        for(int i=0;i<debitsPerMember;i++){
                            UUID id=UUID.randomUUID();
                            ledger.gameWallet(id,actor,d("0.50"),BigDecimal.ZERO,team);
                            ledger.gameWallet(id,actor,d("0.50"),BigDecimal.ZERO,team);
                        }
                        return null;
                    });
                    for(var future:pool.invokeAll(spend))future.get();
                    for(UUID actor:actors)eq(d("320"),ledger.freeUsdt(actor,team),"Each member sees identical debit total");
                    var tasks=new ArrayList<Callable<Void>>();
                    for(int i=0;i<members;i++){
                        final int index=i;
                        tasks.add(()->{
                            UUID actor=actors.get(index);
                            for(int j=0;j<withdrawalsPerMember;j++){
                                UUID receipt=UUID.randomUUID();
                                try{
                                    ledger.teamTransfer(receipt,actor,team,true,BigDecimal.ONE);
                                }catch(IllegalArgumentException insufficient){
                                    continue;
                                }
                                ledger.teamTransfer(receipt,actor,team,true,BigDecimal.ONE);
                                credited.incrementAndGet(index);
                            }
                            return null;
                        });
                    }
                    for(var future:pool.invokeAll(tasks))future.get();
                }finally{pool.shutdownNow();}
                int successes=0;
                for(int i=0;i<members;i++){
                    int count=credited.get(i);successes+=count;
                    eq(BigDecimal.valueOf(count),ledger.balance(actors.get(i)).available(),"Personal withdrawal receipts match actor");
                    eq(BigDecimal.ZERO,ledger.freeUsdt(actors.get(i),team),"No team overdraft");
                }
                must(successes==320,"Exactly 320 of 512 one-dollar withdrawals can succeed");
                eq(BigDecimal.ZERO,ledger.balance(team).available(),"Treasury not a shadow personal account");
                must(ledger.teamCanDisband(team),"No residual liability");
            }
            try(var ledger=new UsdtLedger(path)){
                BigDecimal total=BigDecimal.ZERO;
                for(int i=0;i<members;i++){
                    var actual=ledger.balance(actors.get(i)).available();
                    eq(BigDecimal.valueOf(credited.get(i)),actual,"Receipt amount conserved after reopen");
                    total=total.add(actual);
                }
                eq(d("320"),total,"Initial 640 equals 320 spent plus 320 recovered");
                eq(BigDecimal.ZERO,ledger.teamUsdt(team),"No funds recreated after replay");
                must(ledger.teamCanDisband(team),"Empty terminal team after reopen");
            }
            System.out.printf(java.util.Locale.ROOT,"Team treasury stress: 32 actors, 640 spends+retries, 512 contested withdrawals, 320 approved and 192 refused; exact conservation/reopen; %.1f ms observed.%n",(System.nanoTime()-start)/1_000_000.0);
        }finally{
            Files.deleteIfExists(path);
            Files.deleteIfExists(dir);
        }
    }
}

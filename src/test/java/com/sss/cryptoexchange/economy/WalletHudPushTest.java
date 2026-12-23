package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.UUID;
import static com.sss.cryptoexchange.economy.UsdtLedger.Operation.*;

public final class WalletHudPushTest {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    private static BigDecimal d(String x){return new BigDecimal(x);}
    public static void main(String[] args)throws Exception{
        var dir=Files.createTempDirectory("wallet-hud-");
        var journal=dir.resolve("ledger");
        var owner=UUID.randomUUID();var other=UUID.randomUUID();
        var queue=new ArrayDeque<Runnable>();
        var feed=new WalletHudFeed(queue::add);
        var a=new ArrayList<BigDecimal>();var b=new ArrayList<BigDecimal>();
        Object connection=new Object();
        try{
            try(var ledger=new UsdtLedger(journal)){
                ledger.attachHudFeed(feed);
                ledger.apply(UUID.randomUUID(),SET,owner,null,d("55001548.90"));
                check(queue.isEmpty(),"no work for unsubscribed players");
                feed.start(owner,connection,a::add);feed.sample(ledger,owner);
                queue.remove().run();
                check(a.get(0).equals(d("55001548.90")),"first authoritative snapshot");
                UUID purchase=UUID.randomUUID();
                ledger.shopPurchase(purchase,owner,d("3780"));
                check(queue.size()==1,"shop purchase pushed immediately without a poll");
                queue.remove().run();
                check(a.get(1).equals(d("54997768.90")),"shop and HUD available balance match");
                ledger.shopPurchase(purchase,owner,d("3780"));
                check(queue.isEmpty(),"receipt retry does not push");
                UUID limit=UUID.randomUUID();
                ledger.saveSpotOrder(new SpotOrder(limit,owner,MarketAsset.BTC,SpotOrder.Kind.LIMIT,true,d("1"),d("10"),d("0")));
                queue.remove().run();
                check(a.get(2).equals(d("54997758.90")),"order reserves must affect spendable HUD balance");
                ledger.cancelSpotOrder(owner,limit);
                ledger.shopSale(UUID.randomUUID(),owner,d("0.001"));
                ledger.shopSale(UUID.randomUUID(),owner,d("0.002"));
                check(queue.size()==1,"pending delivery coalesces");
                queue.remove().run();
                check(a.get(3).equals(d("54997768.90")),"release reflected and sub-cent sums not rounded up");
                ledger.shopSale(UUID.randomUUID(),owner,d("0.001"));
                check(queue.isEmpty(),"no packet for same visible cents");
                try{ledger.shopPurchase(UUID.randomUUID(),owner,d("999999999"));throw new AssertionError("debit succeeded");}
                catch(IllegalArgumentException expected){}
                check(queue.isEmpty(),"rejected debit not published");

                Object otherConnection=new Object();
                feed.start(other,otherConnection,b::add);feed.sample(ledger,other);queue.remove().run();
                ledger.apply(UUID.randomUUID(),TRANSFER,owner,other,d("10"));
                check(queue.size()==2,"both transfer participants get their own updates");
                while(!queue.isEmpty())queue.remove().run();
                check(b.get(1).compareTo(ledger.freeUsdt(other))==0,"recipient snapshot");
                ledger.apply(UUID.randomUUID(),GIVE,owner,null,d("2"));
                feed.remove(owner,connection);
                queue.remove().run();
                check(a.size()==5,"disabled HUD ignores queued sends");
                var replacement=new ArrayList<BigDecimal>();
                Object nextConnection=new Object();
                feed.start(owner,nextConnection,replacement::add);feed.sample(ledger,owner);
                feed.remove(owner,connection);
                queue.remove().run();
                check(replacement.size()==1,"old disconnect cannot remove new connection");
                var checkpoint=ledger.prepareExchange(UUID.randomUUID(),owner,true,d("1"));
                check(queue.isEmpty(),"uncommitted checkpoint not published");
                ledger.finishExchange(checkpoint,false);
                check(queue.isEmpty(),"aborted checkpoint not published");
                checkpoint=ledger.prepareExchange(UUID.randomUUID(),owner,true,d("1"));
                ledger.finishExchange(checkpoint,true);
                queue.remove().run();
                check(replacement.size()==2,"committed exchange published");
            }
            try(var reopened=new UsdtLedger(journal)){check(queue.isEmpty(),"replay emits no HUD packets");}
            System.out.println("Wallet HUD: initial, shop, reservations, coalescing, transfer, rejection, restart and reconnect passed");
        }finally{Files.deleteIfExists(journal);Files.deleteIfExists(dir);}
    }
}

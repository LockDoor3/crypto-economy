package com.sss.cryptoexchange.client;

import com.sss.cryptoexchange.economy.MarketAsset;
import com.sss.cryptoexchange.network.ExchangeWire;
import java.math.BigDecimal;
import java.util.AbstractList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;

public final class WalletFrameCacheTest {
    private static BigDecimal d(int n){return BigDecimal.valueOf(n);}
    private static void check(boolean yes,String what){if(!yes)throw new AssertionError(what);}
    private static ExchangeWire.Account account(List<ExchangeWire.ValuePoint> series){
        return new ExchangeWire.Account("",d(50),d(50),d(0),d(60),false,
                List.of(new ExchangeWire.Holding(MarketAsset.SUI,d(2),d(2),null,null),
                        new ExchangeWire.Holding(MarketAsset.BTC,d(0),d(0),null,null)),
                List.of(),List.of(),List.of(),null,series,null,List.of());
    }
    public static void main(String[] args){
        long received=1_000_000_000L,ttl=10_000_000_000L,wall=18_000_000L;
        int[] reads={0};
        var series=new AbstractList<ExchangeWire.ValuePoint>(){
            public int size(){return 1024;}
            public ExchangeWire.ValuePoint get(int i){reads[0]++;return new ExchangeWire.ValuePoint(wall-3_600_000L,d(55));}
        };
        var snapshot=account(series);
        var pins=new HashSet<MarketAsset>();
        var spot=new EnumMap<MarketAsset,ExchangeWire.Quote>(MarketAsset.class);
        spot.put(MarketAsset.SUI,new ExchangeWire.Quote(MarketAsset.SUI,d(5),null,null,null,null,null,null,null,"TRADING",500,null));
        var cache=new WalletFrameCache();
        var original=cache.resolve(snapshot,spot,received,ttl,pins,0,20,9,4,true,received,wall);
        check(original.value().amount().compareTo(d(60))==0 && original.hour().amount().compareTo(d(5))==0,"summary and hour");
        for(int i=1;i<180;i++)check(original==cache.resolve(snapshot,spot,received,ttl,pins,0,20,9,4,true,
                received+i*5_555_555L,wall+i*5),"stable frame recomputed");
        check(reads[0]==1024,"entire series must be scanned once, not once per frame");
        long expiry=received+ttl-500_000_000L;
        check(original==cache.resolve(snapshot,spot,received,ttl,pins,0,20,9,4,true,expiry,wall),"inclusive TTL");
        var expired=cache.resolve(snapshot,spot,received,ttl,pins,0,20,9,4,true,expiry+1,wall);
        check(expired!=original&&expired.value().partial()&&expired.value().amount().compareTo(d(50))==0&&expired.hour()==null,"quote expiry");
        pins.add(MarketAsset.SUI); pins.add(MarketAsset.BTC);
        long stamp=expiry+2;
        var restored=cache.resolve(snapshot,spot,stamp,ttl,pins,0,20,9,4,true,stamp,wall);
        check(!restored.value().partial()&&restored!=expired,"new quotes and favorites");
        pins.remove(MarketAsset.SUI);
        var unpinned=cache.resolve(snapshot,spot,stamp,ttl,pins,0,20,9,4,true,stamp,wall);
        check(unpinned!=restored,"mutating pins invalidates data");
        var sale=cache.resolve(snapshot,spot,stamp,ttl,pins,-1,20,9,4,true,stamp,wall);
        var entries=sale.rows().items().stream().filter(i->i.entry()!=null).toList();
        check(entries.size()==1&&entries.get(0).entry().asset()==MarketAsset.SUI,"zero pinned coin hidden in sell");
        var account2=account(series);
        var fresh=cache.resolve(account2,spot,stamp,ttl,pins,0,20,9,4,true,stamp,wall);
        check(fresh!=sale,"new account and picker");
        check(fresh!=cache.resolve(account2,spot,stamp,ttl,pins,0,20,9,4,true,stamp,wall+60_000),"minute rollover");
        var small=cache.resolve(account2,spot,stamp,ttl,pins,0,18,8,2,false,stamp,wall+60_000);
        check(small.rows().items().stream().allMatch(i->i.entry()!=null&&i.height()==18),"resize");
        spot.clear();cache.invalidate();
        check(cache.resolve(account2,spot,stamp,ttl,pins,0,18,8,2,false,stamp,wall+60_000).value().partial(),"quote reset");
        System.out.println("180 idle wallet frames: one list build and 1024 history points scanned once; TTL, snapshots, pins, picker and layout verified.");
    }
}


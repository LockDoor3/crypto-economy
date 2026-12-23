package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.UUID;

public final class SpotSnapshotBudgetTest {
    private static BigDecimal d(String x) { return new BigDecimal(x); }
    private static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    private static SpotOrder order(UUID owner, MarketAsset asset, boolean buy, String qty) {
        return new SpotOrder(UUID.randomUUID(),owner,asset,SpotOrder.Kind.LIMIT,buy,d(qty),d("15"),d("10"));
    }
    private static void identical(UsdtLedger ledger, UUID owner) {
        var reserved=SpotOrder.saleReservations(ledger.spotOrders(owner));
        for(var asset:MarketAsset.values()) {
            var computed=ledger.spotBalance(owner,asset).subtract(reserved.getOrDefault(asset,BigDecimal.ZERO));
            check(computed.equals(ledger.freeTokens(owner,asset)));
        }
    }
    public static void main(String[] args) throws Exception {
        var owner=UUID.randomUUID();
        var sample=new ArrayList<SpotOrder>();
        for(int i=0;i<20;i++) sample.add(order(owner,i%3==0?MarketAsset.BTC:MarketAsset.ETH,i%4==0,"1.25"));
        int[] visits={0};
        var counted=new AbstractList<SpotOrder>() {
            public int size(){return sample.size();}
            public SpotOrder get(int index){visits[0]++;return sample.get(index);}
        };
        var aggregated=SpotOrder.saleReservations(counted);
        check(visits[0]==20);
        for(var asset:MarketAsset.values()) {
            var expected=sample.stream().filter(o->!o.buy()&&o.asset()==asset)
                    .map(SpotOrder::quantity).reduce(BigDecimal.ZERO,BigDecimal::add);
            check(expected.equals(aggregated.getOrDefault(asset,BigDecimal.ZERO)));
        }

        var dir=Files.createTempDirectory("ce-spot-snapshot-test-"); var file=dir.resolve("ledger.journal");
        try {
            try(var ledger=new UsdtLedger(file)){
                identical(ledger,owner);
                ledger.apply(UUID.randomUUID(),UsdtLedger.Operation.SET,owner,null,d("5000"));
                for (var asset:new MarketAsset[]{MarketAsset.ETH,MarketAsset.BTC})
                    ledger.spotTrade(UUID.randomUUID(),owner,asset,true,d("40"),d("10"),d("100"));
                for(var o:sample.subList(0,12)) ledger.saveSpotOrder(o);
                identical(ledger,owner);
                identical(ledger,UUID.randomUUID());
                ledger.cancelSpotOrder(owner,sample.get(1).id()); identical(ledger,owner);
            }
            try(var ledger=new UsdtLedger(file)){identical(ledger,owner);}
        } finally {Files.deleteIfExists(file);Files.deleteIfExists(dir);}
        System.out.println("Spot account: "+(MarketAsset.values().length*sample.size())+" -> "+visits[0]+" reservation row visits; matches ledger incl cancel/reload.");
    }
}

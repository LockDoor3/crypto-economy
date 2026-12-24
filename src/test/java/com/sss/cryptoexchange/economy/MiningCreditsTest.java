package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.util.UUID;

/** Verifies the two key payout receipt properties without launching a world. */
public final class MiningCreditsTest {
    public static void main(String[] args) throws Exception {
        var path = Files.createTempDirectory("crypto-economy-mining-credit").resolve("ledger.journal");
        var player = UUID.randomUUID();
        var zero = BigDecimal.ZERO;
        var one = BigDecimal.ONE;
        var two = BigDecimal.valueOf(2);
        var supply = BigDecimal.valueOf(100);
        try (UsdtLedger ledger = new UsdtLedger(path)) {
            equal(one, ledger.miningCredit(player, MarketAsset.BTC, zero, one, supply));
            // An acknowledgement can be lost and another minute can finish before the retry.
            equal(one, ledger.miningCredit(player, MarketAsset.BTC, zero, two, supply));
            equal(one, ledger.spotBalance(player, MarketAsset.BTC));
            equal(zero, ledger.balance(player).available());
            equal(two, ledger.miningCredit(player, MarketAsset.ETH, zero, two, supply));
        }
        try (UsdtLedger ledger = new UsdtLedger(path)) {
            equal(one, ledger.miningCredit(player, MarketAsset.BTC, zero, two, supply));
            equal(one, ledger.spotBalance(player, MarketAsset.BTC));
            equal(two, ledger.spotBalance(player, MarketAsset.ETH));
            if (ledger.history(player,0,10).size()!=2)throw new AssertionError("Duplicate mining history");
            boolean refused=false;
            try {ledger.miningCredit(player,MarketAsset.BTC,one,supply,supply);}
            catch(IllegalArgumentException expected){refused=true;}
            if(!refused)throw new AssertionError("Exhausted supply was not enforced");
            equal(one, ledger.spotBalance(player, MarketAsset.BTC));
        }
        sharedSupply();
        verifyTickSupplyView();
        verifyTickSupplyStatus();
        failedRestoreReleasesJournal();
    }

    private static void failedRestoreReleasesJournal() throws Exception {
        var path=Files.createTempDirectory("crypto-economy-mining-bootstrap").resolve("ledger.journal");
        var owner=UUID.randomUUID();
        try(var initial=new UsdtLedger(path)){
            initial.apply(UUID.randomUUID(),UsdtLedger.Operation.GIVE,owner,null,BigDecimal.TEN);
        }
        // Model a claims snapshot that becomes unavailable partway through initialization.
        var interrupted=new java.util.AbstractList<MiningWallet.Outstanding>(){
            @Override public int size(){return 2;}
            @Override public MiningWallet.Outstanding get(int index){
                if(index==0)return new MiningWallet.Outstanding(owner,"BTC",BigDecimal.ZERO,BigDecimal.ONE);
                throw new IllegalStateException("Claims snapshot unavailable");
            }
        };
        try(var unexpected=UsdtLedger.openRestored(path,interrupted)){
            throw new AssertionError("Partially restored wallet opened");
        }catch(IllegalStateException expected){
            if(!"Claims snapshot unavailable".equals(expected.getMessage()))throw expected;
        }
        try(var restored=UsdtLedger.openRestored(path,java.util.List.of())){
            equal(BigDecimal.TEN,restored.balance(owner).available());
            equal(BigDecimal.TEN,restored.availableSpotSupply(MarketAsset.BTC,BigDecimal.TEN));
        }
    }

    private static void sharedSupply() throws Exception {
        var path=Files.createTempDirectory("crypto-economy-shared-supply").resolve("ledger.journal");
        var first=UUID.randomUUID();
        var second=UUID.randomUUID();
        var coin=MarketAsset.BTC;
        var capacity=BigDecimal.TEN;
        var six=BigDecimal.valueOf(6);
        var four=BigDecimal.valueOf(4);
        try(var ledger=new UsdtLedger(path)){
            equal(six,ledger.reserveMining(first,coin,six,capacity));
            equal(four,ledger.availableSpotSupply(coin,capacity));
            boolean refused=false;
            try{ledger.requireSpotSupply(coin,six,capacity);}catch(IllegalArgumentException expected){refused=true;}
            if(!refused)throw new AssertionError("Spot ignored reserved mining supply");
            equal(four,ledger.reserveMining(second,coin,six,capacity));
            equal(BigDecimal.ZERO,ledger.reserveMining(second,coin,BigDecimal.ONE,capacity));
            equal(six,ledger.miningCredit(first,coin,BigDecimal.ZERO,six,capacity));
            equal(BigDecimal.ZERO,ledger.availableSpotSupply(coin,capacity));
        }
        try(var ledger=new UsdtLedger(path)){
            ledger.restoreMiningReservations(java.util.List.of(new MiningWallet.Outstanding(first,"BTC",BigDecimal.ZERO,six),
                    new MiningWallet.Outstanding(second,"BTC",BigDecimal.ZERO,four)));
            equal(BigDecimal.ZERO,ledger.availableSpotSupply(coin,capacity));
            equal(six,ledger.miningCredit(first,coin,BigDecimal.ZERO,six,capacity));
            equal(four,ledger.miningCredit(second,coin,BigDecimal.ZERO,four,capacity));
            equal(capacity,ledger.serverSpotHoldings(coin));
            equal(BigDecimal.ZERO,ledger.availableSpotSupply(coin,capacity));
        }
    }

    private static void verifyTickSupplyView() throws Exception {
        var path = Files.createTempDirectory("crypto-economy-mining-view").resolve("ledger.journal");
        var owner = UUID.randomUUID();
        var buyer = UUID.randomUUID();
        var coin = MarketAsset.ETH;
        var cap = BigDecimal.TEN;
        try (var ledger = new UsdtLedger(path)) {
            if (ledger.miningSupplyView(coin, null) != null) throw new AssertionError("Unknown supply must stay unknown");
            // A tick can read the last committed state even while the journal worker owns the monitor.
            synchronized (ledger) {
                var read = java.util.concurrent.CompletableFuture.supplyAsync(() -> ledger.miningSupplyView(coin, cap));
                equal(cap, read.get(5, java.util.concurrent.TimeUnit.SECONDS));
            }
            ledger.reserveMining(owner, coin, BigDecimal.valueOf(4), cap);
            equal(BigDecimal.valueOf(6), ledger.miningSupplyView(coin, cap));
            ledger.miningCredit(owner, coin, BigDecimal.ZERO, BigDecimal.valueOf(4), cap);
            equal(BigDecimal.valueOf(6), ledger.miningSupplyView(coin, cap));
            ledger.apply(UUID.randomUUID(), UsdtLedger.Operation.GIVE, buyer, null, BigDecimal.TEN);
            ledger.spotTrade(UUID.randomUUID(), buyer, coin, true, BigDecimal.ONE, BigDecimal.TEN, cap);
            equal(BigDecimal.valueOf(5), ledger.miningSupplyView(coin, cap));
            ledger.transfer(UUID.randomUUID(), buyer, "Buyer", owner, "Owner", coin, BigDecimal.ONE, BigDecimal.TEN);
            equal(new BigDecimal("5.02"), ledger.miningSupplyView(coin, cap));
            ledger.spotTrade(UUID.randomUUID(), owner, coin, false, BigDecimal.ONE, BigDecimal.TEN, cap);
            equal(new BigDecimal("6.02"), ledger.miningSupplyView(coin, cap));
            ledger.setSpotLimit(UUID.randomUUID(), owner, coin, BigDecimal.valueOf(8));
            equal(new BigDecimal("4.02"), ledger.miningSupplyView(coin, null));
        }
        var claims = java.util.List.of(new MiningWallet.Outstanding(owner, "ETH", BigDecimal.valueOf(4), BigDecimal.ONE));
        var ledger = UsdtLedger.openRestored(path, claims);
        try (ledger) {
            equal(new BigDecimal("3.02"), ledger.miningSupplyView(coin, null));
            equal(ledger.availableSpotSupply(coin, cap), ledger.miningSupplyView(coin, cap));
            ledger.setSpotLimit(UUID.randomUUID(), owner, coin, BigDecimal.ZERO);
            equal(BigDecimal.ZERO, ledger.miningSupplyView(coin, cap));
        }
        if (ledger.miningSupplyView(coin, cap) != null) throw new AssertionError("Closed wallet must stay unavailable");
    }

    private static void verifyTickSupplyStatus() throws Exception {
        var path = Files.createTempDirectory("crypto-economy-mining-status").resolve("ledger.journal");
        var owner = UUID.randomUUID();
        var coin = MarketAsset.ETH;
        var cap = BigDecimal.TEN;
        var unit = BigDecimal.valueOf(1,8);
        var ledger = new UsdtLedger(path);
        try (ledger) {
            supplyStatus(ledger,coin,null,7);
            supplyStatus(ledger,coin,BigDecimal.ONE.negate(),6);
            supplyStatus(ledger,coin,BigDecimal.ZERO,6);
            supplyStatus(ledger,coin,new BigDecimal("0.000000009999"),6);
            supplyStatus(ledger,coin,unit,0);
            supplyStatus(ledger,coin,new BigDecimal("0.000000010000"),0);
            // Status remains lock-free even if the storage thread owns the ledger monitor.
            synchronized(ledger) {
                var read=java.util.concurrent.CompletableFuture.supplyAsync(()->ledger.miningSupplyStatus(coin,cap));
                if(read.get(5,java.util.concurrent.TimeUnit.SECONDS)!=0)throw new AssertionError("Wrong supply status");
            }
            ledger.reserveMining(owner,coin,BigDecimal.valueOf(4),cap);
            supplyStatus(ledger,coin,new BigDecimal("4.000000009999"),6);
            supplyStatus(ledger,coin,new BigDecimal("4.00000001"),0);
            // Compare against the previous arithmetic across differing scales and signs.
            java.util.Random random=new java.util.Random(5120);
            for(int i=0;i<2000;i++){
                var testCap=BigDecimal.valueOf(random.nextLong(800_000_000L)-200_000_000L, random.nextInt(13));
                var old=ledger.miningSupplyView(coin,testCap);
                supplyStatus(ledger,coin,testCap,old==null?7:old.compareTo(unit)<0?6:0);
            }
            ledger.miningCredit(owner,coin,BigDecimal.ZERO,BigDecimal.valueOf(4),cap);
            supplyStatus(ledger,coin,new BigDecimal("4.000000009"),6);
            supplyStatus(ledger,coin,new BigDecimal("4.000000010"),0);
            ledger.setSpotLimit(UUID.randomUUID(),owner,coin,new BigDecimal("4.00000001"));
            supplyStatus(ledger,coin,null,0);
            supplyStatus(ledger,coin,BigDecimal.ZERO,0);
            ledger.setSpotLimit(UUID.randomUUID(),owner,coin,BigDecimal.valueOf(4));
            supplyStatus(ledger,coin,cap,6);
            supplyStatus(ledger,coin,null,6);
        }
        supplyStatus(ledger,coin,cap,7);
        try(var restored=new UsdtLedger(path)){
            supplyStatus(restored,coin,null,6);
            supplyStatus(restored,coin,cap,6);
        }
    }

    private static void supplyStatus(UsdtLedger ledger,MarketAsset coin,BigDecimal cap,int expected){
        var old=ledger.miningSupplyView(coin,cap);
        int prior=old==null?7:old.compareTo(BigDecimal.valueOf(1,8))<0?6:0;
        if(prior!=expected||ledger.miningSupplyStatus(coin,cap)!=expected)
            throw new AssertionError("Mining supply status mismatch at cap "+cap+" expected "+expected);
    }

    private static void equal(BigDecimal expected,BigDecimal actual){
        if(expected.compareTo(actual)!=0)throw new AssertionError("Expected "+expected+" but got "+actual);
    }
}

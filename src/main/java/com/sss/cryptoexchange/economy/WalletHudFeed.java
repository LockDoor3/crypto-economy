package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.BooleanSupplier;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;

/** Connection-scoped observers of spendable in-game USDT; never mutates the ledger.
 * Sampling happens on the storage worker after a commit. Delivery stays on the server thread
 * and coalesces changes while that thread is busy, without a timer or periodic wallet reads. */
final class WalletHudFeed {
    private final ConcurrentHashMap<UUID,Watch> watches=new ConcurrentHashMap<>();
    private final Executor server;
    private final Function<UUID,UUID> currentTeam;
    private final BooleanSupplier available;
    WalletHudFeed(Executor server){this(server,ignored->null,()->true);}
    WalletHudFeed(Executor server,Function<UUID,UUID> currentTeam,BooleanSupplier available){
        this.server=server;this.currentTeam=currentTeam;this.available=available;
    }

    void start(UUID owner,Object connection,Consumer<BigDecimal> send){
        watches.put(owner,new Watch(owner,connection,send));
    }
    void remove(UUID owner,Object connection){
        var watch=watches.get(owner);
        if(watch!=null&&watch.connection==connection)watches.remove(owner,watch);
    }
    void sample(UsdtLedger ledger,UUID owner){
        var watch=watches.get(owner);
        if(watch!=null&&available.getAsBoolean())sample(ledger,watch,currentTeam.apply(owner));
    }
    void sampleTeam(UsdtLedger ledger,UUID changedTeam){
        if(changedTeam==null||!available.getAsBoolean())return;
        for(var watch:watches.values()){
            UUID team=currentTeam.apply(watch.owner);
            if(changedTeam.equals(team))sample(ledger,watch,team);
        }
    }
    void sampleAll(UsdtLedger ledger){
        if(!available.getAsBoolean())return;
        for(var watch:watches.values())sample(ledger,watch,currentTeam.apply(watch.owner));
    }
    private void sample(UsdtLedger ledger,Watch watch,UUID fundingTeam){
        watch.offer(new Snapshot(fundingTeam,ledger.freeUsdt(watch.owner,fundingTeam).max(BigDecimal.ZERO).setScale(2,RoundingMode.DOWN)));
    }

    private record Snapshot(UUID fundingTeam,BigDecimal value) {}
    private final class Watch {
        private final UUID owner;
        private final Object connection;
        private final Consumer<BigDecimal> send;
        private Snapshot latest;
        private BigDecimal sent;
        private boolean queued;
        Watch(UUID owner,Object connection,Consumer<BigDecimal> send){
            this.owner=owner;this.connection=connection;this.send=send;
        }
        synchronized void offer(Snapshot value){
            if(value.equals(latest)&&(queued||value.value().equals(sent)))return;
            latest=value;
            if(queued)return;
            queued=true;
            try{server.execute(this::flush);}
            catch(RejectedExecutionException stopping){queued=false;}
        }
        private void flush(){
            Snapshot value;
            synchronized(this){
                queued=false;
                value=latest;
                if(value==null||!available.getAsBoolean()||!Objects.equals(value.fundingTeam(),currentTeam.apply(owner))||value.value().equals(sent))return;
                sent=value.value();
            }
            if(watches.get(owner)==this)send.accept(value.value());
        }
    }
}

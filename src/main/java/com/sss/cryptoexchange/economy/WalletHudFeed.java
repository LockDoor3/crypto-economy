package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;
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
    WalletHudFeed(Executor server){this.server=server;}

    void start(UUID owner,Object connection,Consumer<BigDecimal> send){
        watches.put(owner,new Watch(owner,connection,send));
    }
    void remove(UUID owner,Object connection){
        var watch=watches.get(owner);
        if(watch!=null&&watch.connection==connection)watches.remove(owner,watch);
    }
    void sample(UsdtLedger ledger,UUID owner){
        var watch=watches.get(owner);
        if(watch!=null)watch.offer(ledger.freeUsdt(owner).max(BigDecimal.ZERO).setScale(2,RoundingMode.DOWN));
    }

    private final class Watch {
        private final UUID owner;
        private final Object connection;
        private final Consumer<BigDecimal> send;
        private BigDecimal latest,sent;
        private boolean queued;
        Watch(UUID owner,Object connection,Consumer<BigDecimal> send){
            this.owner=owner;this.connection=connection;this.send=send;
        }
        synchronized void offer(BigDecimal value){
            if(value.equals(latest))return;
            latest=value;
            if(queued)return;
            queued=true;
            try{server.execute(this::flush);}
            catch(RejectedExecutionException stopping){queued=false;}
        }
        private void flush(){
            BigDecimal value;
            synchronized(this){
                queued=false;
                value=latest;
                if(value.equals(sent))return;
                sent=value;
            }
            if(watches.get(owner)==this)send.accept(value);
        }
    }
}

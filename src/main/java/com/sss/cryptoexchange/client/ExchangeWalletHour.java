package com.sss.cryptoexchange.client;

import com.sss.cryptoexchange.network.ExchangeWire.ValuePoint;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/** Difference in total equity (including changes in holdings), not a market change or P/L. */
final class ExchangeWalletHour {
    private static final long HOUR=3_600_000L, TOLERANCE=120_000L;
    record Change(BigDecimal amount, BigDecimal percent) {}
    private ExchangeWalletHour() {}

    static Change change(BigDecimal equity,List<ValuePoint> series,long now){
        if(equity==null||series==null||now<HOUR)return null;
        long target=(now/60_000L)*60_000L-HOUR;
        ValuePoint anchor=null;
        for(var point:series)if(point!=null&&point.time()<=target&&point.time()>=target-TOLERANCE
                &&point.value()!=null&&point.value().signum()>=0&&(anchor==null||point.time()>anchor.time()))anchor=point;
        if(anchor==null)return null;
        var delta=equity.subtract(anchor.value());
        return new Change(delta,anchor.value().signum()==0?null:
                delta.multiply(BigDecimal.valueOf(100)).divide(anchor.value(),2,RoundingMode.HALF_UP));
    }
}

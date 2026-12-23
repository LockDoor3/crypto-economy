package com.sss.cryptoeconomy;

import java.math.BigDecimal;
import java.math.BigInteger;

/** Client presentation only: exact integer interpolation, independent of wallet state. */
final class MarketSaleAnimation {
    private static final long COUNT_MS=440, HOLD_MS=3050, FADE_IN_MS=180, FADE_MS=500;
    private static final long FADE_IN_CUBE=FADE_IN_MS*FADE_IN_MS*FADE_IN_MS;
    private static final BigInteger COUNT_SQUARED=BigInteger.valueOf(COUNT_MS*COUNT_MS);
    private BigInteger from=BigInteger.ZERO, target=BigInteger.ZERO;
    private long started,opacitySince;
    private int opacityAtStart;

    void add(BigInteger credited,long now){
        if(credited.signum()<=0)return;
        if(active(now)){
            from=cents(now);
            target=target.add(credited);
            if(now-started>HOLD_MS){
                // If a new receipt arrives during the fade, resume from the current opacity.
                opacityAtStart=alpha(now);
                opacitySince=now;
            }
        }else{
            from=BigInteger.ZERO;
            target=credited;
            opacitySince=now;
            opacityAtStart=0;
        }
        started=now;
    }

    static String label(BigInteger cents,boolean purchase){
        var amount=new BigDecimal(cents,2);
        return (purchase?"-":"+")+ShopPriceDisplay.compactDollars(amount).replace(" ","");
    }

    BigInteger target(){return target;}
    boolean active(long now){return target.signum()>0&&now-started<HOLD_MS+FADE_MS;}
    BigInteger cents(long now){
        long left=COUNT_MS-Math.min(COUNT_MS,Math.max(0,now-started));
        if(left==0)return target;
        return from.add(target.subtract(from).multiply(BigInteger.valueOf(COUNT_MS*COUNT_MS-left*left))
                .divide(COUNT_SQUARED));
    }
    int alpha(long now){
        if(!active(now))return 0;
        long age=Math.max(0,now-started);
        if(age<=HOLD_MS){
            long fadeIn=Math.min(FADE_IN_MS,Math.max(0,now-opacitySince));
            long ease=fadeIn*fadeIn*(3*FADE_IN_MS-2*fadeIn);
            return opacityAtStart+(int)((255-opacityAtStart)*ease/FADE_IN_CUBE);
        }
        return (int)(255*(FADE_MS-(age-HOLD_MS))/FADE_MS);
    }
}

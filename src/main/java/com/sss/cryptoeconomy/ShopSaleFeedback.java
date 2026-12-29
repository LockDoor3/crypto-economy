package com.sss.cryptoeconomy;

import java.math.BigInteger;
import java.util.function.DoubleUnaryOperator;

/** Presentation only: aggregates settled receipts, never changes a wallet or inventory. */
final class ShopSaleFeedback {
    private static final int HOLD_MS=775, FADE_MS=575;
    private BigInteger pending=BigInteger.ZERO;
    private BigInteger shown=BigInteger.ZERO;
    private long shownAt=-1;

    void record(BigInteger credited){
        if(credited.signum()>0)pending=pending.add(credited);
    }

    boolean hasPending(){return pending.signum()!=0;}

    /** Call only when no purchase/study dialog covers the deposit slot. */
    void present(long now){
        if(!hasPending())return;
        if(!visible(now))shown=BigInteger.ZERO;
        shown=shown.add(pending);
        pending=BigInteger.ZERO;
        shownAt=now;
    }

    BigInteger amount(){return shown;}

    int alpha(long now, DoubleUnaryOperator ease){
        if(!visible(now))return 0;
        double fade=1-ease.applyAsDouble((now-shownAt-HOLD_MS)/(double)FADE_MS);
        return (int)Math.round(255*fade);
    }

    private boolean visible(long now){return shownAt>=0&&now-shownAt<HOLD_MS+FADE_MS;}
}

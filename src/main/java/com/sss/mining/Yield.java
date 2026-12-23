package com.sss.mining;

import java.math.*;

final class Yield {
    // Work is measured in hundredths of MH/s accumulated over ticks.
    static final BigDecimal DIVISOR=BigDecimal.valueOf(32L*100*20*3600*10000);
    static BigDecimal hourly(BigDecimal base,long hash100){
        return base.multiply(BigDecimal.valueOf(hash100)).divide(BigDecimal.valueOf(3200));
    }
    static int power(int base,int speed,int saving){
        return Math.toIntExact(((long)base*speed*Math.max(1,100-saving)+9999)/10000);
    }
    static String show(BigDecimal n,int coin){
        return n==null?"—":n.setScale(coin==0?5:3,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
    record Payment(BigDecimal amount,BigDecimal remainder){}
    static Payment split(BigDecimal numerator){
        BigDecimal amount=numerator.divide(DIVISOR,8,RoundingMode.DOWN);
        return new Payment(amount,numerator.subtract(DIVISOR.multiply(amount)));
    }
}
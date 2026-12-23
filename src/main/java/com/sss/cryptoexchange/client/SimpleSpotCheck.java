package com.sss.cryptoexchange.client;

import com.sss.cryptoexchange.economy.ExchangeRates;
import com.sss.cryptoexchange.economy.SpotMath;
import java.math.BigDecimal;

final class SimpleSpotCheck {
    private SimpleSpotCheck() {}
    enum Reason {READY,FROZEN,WAIT_MARKET,WAIT_ACCOUNT,ENTER_AMOUNT,BELOW_MIN,FUNDS,COINS,SUPPLY,SIZE_LIMIT}

    static Reason check(boolean buying,boolean paused,BigDecimal rate,BigDecimal entered,BigDecimal quantity,
                        BigDecimal freeUsdt,BigDecimal freeCoins,BigDecimal marketSupply){
        if(paused)return Reason.FROZEN;
        if(!positive(rate))return Reason.WAIT_MARKET;
        if(freeUsdt==null||freeCoins==null||(buying&&marketSupply==null))return Reason.WAIT_ACCOUNT;
        if(!positive(entered))return Reason.ENTER_AMOUNT;
        if(!positive(quantity))return Reason.BELOW_MIN;
        if(quantity.compareTo(ExchangeRates.MAX_TOKEN_QUANTITY)>0)return Reason.SIZE_LIMIT;
        var total=quantity.multiply(rate);
        if(total.compareTo(ExchangeRates.MIN_SPOT_TRADE_USDT)<0)return Reason.BELOW_MIN;
        if(buying){
            var debit=SpotMath.settle(total,true);
            if(debit.compareTo(SpotMath.MAX_BUY_USDT)>0)return Reason.SIZE_LIMIT;
            if(debit.compareTo(freeUsdt)>0)return Reason.FUNDS;
            if(quantity.compareTo(marketSupply)>0)return Reason.SUPPLY;
        }else if(quantity.compareTo(freeCoins)>0)return Reason.COINS;
        return Reason.READY;
    }

    private static boolean positive(BigDecimal n){return n!=null&&n.signum()>0;}
}

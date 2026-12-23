package com.sss.cryptoexchange.client;

import java.math.BigDecimal;
import static com.sss.cryptoexchange.client.SimpleSpotCheck.Reason.*;

public final class SimpleSpotCheckTest {
    public static void main(String[] args) {
        expect(BELOW_MIN,true,4,4,100,10,100);
        expect(BELOW_MIN,false,4,4,100,10,100);
        expect(READY,true,5,5,5,10,100);
        expect(READY,false,5,5,100,5,100);
        expect(BELOW_MIN,true,5,0,100,10,100);
        expect(FUNDS,true,6,6,5,10,100);
        expect(SUPPLY,true,6,6,100,10,5);
        expect(COINS,false,6,6,100,5,100);
        expect(ENTER_AMOUNT,true,0,0,100,10,100);
        var cap=com.sss.cryptoexchange.economy.SpotMath.MAX_BUY_USDT;
        var wallet=com.sss.cryptoexchange.economy.ExchangeRates.MAX_USDT;
        var quantity=BigDecimal.ONE;
        check(SimpleSpotCheck.check(true,false,cap,quantity,quantity,wallet,quantity,quantity)==READY,
                "exact maximum spot buy is available");
        check(SimpleSpotCheck.check(true,false,cap.add(new BigDecimal("0.00000001")),quantity,quantity,
                wallet,quantity,quantity)==SIZE_LIMIT,"one smallest unit above server buy limit is rejected in preview");
        for(int h=30;h<250;h++){
            var space=new ExchangeSimpleLayout.Box(4,8,236,h);
            var view=ExchangeSimpleLayout.tradeForm(space);
            check(view.form().bottom()<=view.notice().y()&&view.notice().bottom()<=space.bottom(),"notice outside form inside trade area");
            if(h>=64)check(view.notice().height()>=9&&view.form().height()>=49,"visible reason and interactive fields");
        }
        System.out.println("Spot minimum, balance/supply reasons, and trade notice placement passed.");
    }
    private static void expect(SimpleSpotCheck.Reason reason,boolean buy,long input,long quantity,long funds,long free,long supply){
        var got=SimpleSpotCheck.check(buy,false,BigDecimal.ONE,BigDecimal.valueOf(input),BigDecimal.valueOf(quantity),
                BigDecimal.valueOf(funds),BigDecimal.valueOf(free),BigDecimal.valueOf(supply));
        check(got==reason,"expected "+reason+" but got "+got);
    }
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
}

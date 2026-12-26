package com.sss.cryptoeconomy.realty;

import com.sss.cryptoexchange.economy.RealtyWallet;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import com.sss.cryptoexchange.client.CompactAmounts;

record RealtyCardPrice(BigInteger materials,BigInteger labor,BigInteger fee,boolean complete) {
    private static final BigDecimal COMPACT_AT=BigDecimal.valueOf(10_000_000);
    private static final String[] SUFFIX={"","K","M","B","T","Qa","Qi","Sx","Sp","Oc","No","Dc"};

    static RealtyCardPrice normal(BigInteger materials,boolean complete,int blocks) {return normal(materials,complete,blocks,false);}
    static RealtyCardPrice normal(BigInteger materials,boolean complete,int blocks,boolean perk) {
        long rate=RealtySpeed.NORMAL.cents(perk);
        return new RealtyCardPrice(materials,BigInteger.valueOf(rate).multiply(BigInteger.valueOf(blocks)),
                BigInteger.valueOf(blocks==0?0:RealtyWallet.ORDER_FEE_CENTS),complete);
    }

    BigInteger total(){return materials.add(labor).add(fee);}
    boolean withinOrderLimit(){return total().compareTo(BigInteger.valueOf(Long.MAX_VALUE))<=0;}
    enum Tone { NEUTRAL, ESTIMATE, SHORTFALL, AFFORDABLE }

    Tone tone(BigInteger availableBalance) {
        if (availableBalance == null) return Tone.NEUTRAL;
        if (availableBalance.compareTo(total()) < 0) return Tone.SHORTFALL;
        if (!withinOrderLimit()) return Tone.NEUTRAL;
        return complete ? Tone.AFFORDABLE : Tone.ESTIMATE;
    }

    String cardLabel(boolean russian){return "\u2248 "+format(total(),russian,true)+(complete?"":"*");}

    static String format(BigInteger cents,boolean russian,boolean compact) {
        var amount=new BigDecimal(cents,2);
        if(compact&&amount.compareTo(COMPACT_AT)>=0){
            int power=Math.min(SUFFIX.length-1,(amount.precision()-amount.scale()-1)/3);
            var number=amount.movePointLeft(power*3).setScale(2,RoundingMode.DOWN).stripTrailingZeros().toPlainString();
            return number+SUFFIX[power]+" USDT";
        }
        return exact(cents)+" USDT";
    }

    static String exact(BigInteger cents){return CompactAmounts.moneyFull(new BigDecimal(cents,2));}
    static String exact(long cents){return CompactAmounts.moneyFull(BigDecimal.valueOf(cents,2));}
}

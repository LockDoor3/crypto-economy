package com.sss.cryptoexchange.economy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.EnumMap;

/** Achievement-only average cost. Mining is income at the payout, not trading profit.
 * Unpriced legacy mining units have no provable trading P&L. Sales of a mixed pool
 * realize the proportion of proceeds attributable to its known-basis units. */
final class AchievementTradeBasis {
    private static final BigDecimal ZERO=BigDecimal.ZERO;
    private static BigDecimal part(BigDecimal total,BigDecimal units,BigDecimal all) {
        if(total.signum()==0||units.signum()==0)return ZERO;
        if(units.compareTo(all)==0)return total;
        return total.multiply(units).divide(all,48,RoundingMode.HALF_EVEN);
    }
    private record Pool(BigDecimal cost,BigDecimal unknown) {
        static final Pool EMPTY=new Pool(ZERO,ZERO);
        Pool share(BigDecimal units,BigDecimal all){return new Pool(part(cost,units,all),part(unknown,units,all));}
        Pool plus(Pool p){return new Pool(cost.add(p.cost),unknown.add(p.unknown));}
        Pool minus(Pool p){return new Pool(cost.subtract(p.cost),unknown.subtract(p.unknown));}
    }
    private final EnumMap<MarketAsset,Pool> assets=new EnumMap<>(MarketAsset.class);
    private BigDecimal realized=ZERO;
    BigDecimal realized(){return realized;}
    void profit(BigDecimal value){realized=realized.add(value);}
    void buy(MarketAsset a,BigDecimal cost){receive(a,new Pool(cost,ZERO));}
    void mined(MarketAsset a,BigDecimal units,BigDecimal quote){
        receive(a,quote==null?new Pool(ZERO,units):new Pool(units.multiply(quote),ZERO));
    }
    void sell(MarketAsset a,BigDecimal prior,BigDecimal units,BigDecimal proceeds){
        Pool taken=take(a,units,prior);
        profit(proceeds.subtract(part(proceeds,taken.unknown,units)).subtract(taken.cost));
    }
    void transfer(MarketAsset a,BigDecimal prior,BigDecimal gross,BigDecimal net,AchievementTradeBasis to,boolean legacyMining){
        Pool sent=take(a,gross,prior);
        if(legacyMining)to.mined(a,net,null);
        else to.receive(a,sent.share(net,gross)); // the transfer fee has no surviving units/basis
    }
    private void receive(MarketAsset a,Pool p){assets.merge(a,p,Pool::plus);}
    private Pool take(MarketAsset a,BigDecimal units,BigDecimal all){
        Pool current=assets.getOrDefault(a,Pool.EMPTY);
        if(units.compareTo(all)==0){assets.remove(a);return current;}
        Pool taken=current.share(units,all); assets.put(a,current.minus(taken)); return taken;
    }
}

package com.sss.cryptoeconomy.achievement;

import java.math.BigInteger;
import java.util.EnumMap;
import java.util.List;
import static com.sss.cryptoeconomy.achievement.AchievementRules.*;
import static com.sss.cryptoeconomy.achievement.AchievementRules.Category.*;
import static com.sss.cryptoeconomy.achievement.AchievementRules.Tier.*;
import static com.sss.cryptoeconomy.achievement.AchievementRules.Metric.*;

/** Every approved criterion, exact boundary, independent AND conditions and ordered permanence. */
public final class AchievementRulesExhaustiveTest {
    private static int checks;
    private static final BigInteger Z=BigInteger.ZERO, ONE=BigInteger.ONE;
    private record Target(Metric metric,BigInteger value){}
    private record Expected(Category category,Tier tier,List<Target> targets){}
    private static Target count(Metric m,long n){return new Target(m,BigInteger.valueOf(n));}
    private static Target usd(Metric m,long dollars){return new Target(m,BigInteger.valueOf(dollars).multiply(BigInteger.valueOf(100)));}
    private static Expected e(Category c,Tier t,Target... values){return new Expected(c,t,List.of(values));}
    private static void ok(boolean b,String why){checks++;if(!b)throw new AssertionError(why);}
    private static BigInteger get(EnumMap<Metric,BigInteger> v,Metric metric){return v.getOrDefault(metric,Z);}
    private static long l(EnumMap<Metric,BigInteger> v,Metric metric){return get(v,metric).longValueExact();}
    private static Stats stats(EnumMap<Metric,BigInteger> v,long catalogSize){
        return new Stats(get(v,WEALTH),l(v,BUILDINGS),get(v,BUILD_SPENT),l(v,ITEMS),l(v,CATALOG_SHARE),catalogSize,
            l(v,MINING_PAYOUTS),get(v,MINING_USDT),l(v,TRADES),get(v,TRADING_PROFIT),get(v,CRYPTO_VALUE),get(v,WHOLE_COIN).signum()>0,
            get(v,BEST_NET_WIN),l(v,ALL_GAMES_ROUNDS),get(v,ALL_GAMES_BEST_NET_WIN),get(v,BEST_WIN_MULTIPLIER),get(v,GAMBLING_TURNOVER));
    }
    private static Card card(Expected entry,EnumMap<Metric,BigInteger> v){
        return AchievementRules.evaluate(stats(v,101)).get(entry.category.ordinal()*5+entry.tier.ordinal());
    }
    public static void main(String[] args){
        var expected=List.of(
            e(GENERAL,COPPER,usd(WEALTH,2500)),e(GENERAL,IRON,usd(WEALTH,50000)),
            e(GENERAL,GOLD,usd(WEALTH,1000000)),e(GENERAL,DIAMOND,usd(WEALTH,50000000)),e(GENERAL,NETHERITE,usd(WEALTH,1000000000)),
            e(REALTY,COPPER,count(BUILDINGS,1)),e(REALTY,IRON,count(BUILDINGS,3),usd(BUILD_SPENT,50000)),
            e(REALTY,GOLD,count(BUILDINGS,5),usd(BUILD_SPENT,500000)), e(REALTY,DIAMOND,count(BUILDINGS,10),usd(BUILD_SPENT,2500000)),
            e(REALTY,NETHERITE,count(BUILDINGS,20),usd(BUILD_SPENT,50000000)),
            e(SHOP,COPPER,count(ITEMS,5)),e(SHOP,IRON,count(ITEMS,25)),e(SHOP,GOLD,count(ITEMS,100)),
            e(SHOP,DIAMOND,count(CATALOG_SHARE,51)),e(SHOP,NETHERITE,count(CATALOG_SHARE,81)),
            e(MINING,COPPER,count(MINING_PAYOUTS,1)),e(MINING,IRON,usd(MINING_USDT,25000)),
            e(MINING,GOLD,usd(MINING_USDT,500000)),e(MINING,DIAMOND,usd(MINING_USDT,20000000)),e(MINING,NETHERITE,usd(MINING_USDT,500000000)),
            e(EXCHANGE,COPPER,count(TRADES,1)),e(EXCHANGE,IRON,usd(TRADING_PROFIT,1000),usd(CRYPTO_VALUE,25000)),
            e(EXCHANGE,GOLD,usd(TRADING_PROFIT,50000),usd(CRYPTO_VALUE,500000)),e(EXCHANGE,DIAMOND,usd(TRADING_PROFIT,1000000),usd(CRYPTO_VALUE,25000000)),
            e(EXCHANGE,NETHERITE,count(WHOLE_COIN,1)),
            e(GAMBLING,COPPER,usd(BEST_NET_WIN,100)),e(GAMBLING,IRON,usd(BEST_NET_WIN,20000),count(ALL_GAMES_ROUNDS,1)),
            e(GAMBLING,GOLD,usd(BEST_NET_WIN,100000),count(ALL_GAMES_ROUNDS,10)),
            e(GAMBLING,DIAMOND,usd(ALL_GAMES_BEST_NET_WIN,1000000),count(BEST_WIN_MULTIPLIER,10000)),
            e(GAMBLING,NETHERITE,usd(GAMBLING_TURNOVER,2500000000L),count(BEST_WIN_MULTIPLIER,25000)));
        ok(expected.size()==COUNT,"all 30 cards explicitly enumerated");
        int conditions=0;
        for(var entry:expected){
            String label=entry.category+"/"+entry.tier;
            var exact=new EnumMap<Metric,BigInteger>(Metric.class);
            entry.targets.forEach(t->exact.put(t.metric,t.value));
            var card=card(entry,exact);
            ok(card.category()==entry.category&&card.tier()==entry.tier,label+" identity");
            ok(card.requirements().size()==entry.targets.size(),label+" exact condition count");
            for(var target:entry.targets){
                conditions++;
                var r=card.requirements().stream().filter(x->x.metric()==target.metric).findFirst().orElseThrow();
                ok(r.target().equals(target.value),label+" "+target.metric+" exact approved target");
                ok(r.current().equals(target.value)&&r.complete()&&r.progress()==10000,label+" exact boundary");
                var below=new EnumMap<Metric,BigInteger>(exact);below.put(target.metric,target.value.subtract(ONE));
                var failed=card(entry,below);
                ok(!failed.complete()&&failed.progress()<10000,label+" independent criterion one unit below");
                var above=new EnumMap<Metric,BigInteger>(exact);above.put(target.metric,target.value.add(ONE));
                ok(card(entry,above).complete()&&card(entry,above).progress()==10000,label+" above threshold");
                var zero=new EnumMap<Metric,BigInteger>(exact);zero.put(target.metric,Z);
                ok(!card(entry,zero).complete()&&card(entry,zero).progress()==0,label+" AND bottleneck");
            }
            ok(card.complete()&&card.progress()==10000,label+" all requirements exact");
            int shift=entry.category.ordinal()*5,earlier=((1<<entry.tier.ordinal())-1)<<shift,bit=1<<card.index();
            ok(AchievementRules.advance(earlier,List.of(card))==(earlier|bit),label+" earn after prior");
            if(entry.tier!=COPPER)ok(AchievementRules.advance(0,List.of(card))==0,label+" cannot skip");
            ok(AchievementRules.advance(earlier|bit,AchievementRules.evaluate(Stats.empty()))==(earlier|bit),label+" durable award");
        }
        var huge=new Requirement(GAMBLING_TURNOVER,BigInteger.TEN.pow(100),BigInteger.valueOf(250000000000L));
        ok(huge.progress()==10000&&huge.complete(),"large value cannot overflow");
        var negative=new Requirement(WEALTH,BigInteger.valueOf(-4),ONE);
        ok(negative.current().equals(Z)&&negative.progress()==0,"negative input clamps");
        for(long size=0;size<=2000;size++){
            var v=new EnumMap<Metric,BigInteger>(Metric.class);v.put(CATALOG_SHARE,BigInteger.valueOf(size));
            var cards=AchievementRules.evaluate(stats(v,size));
            for(int t=3;t<=4;t++){
                var r=cards.get(SHOP.ordinal()*5+t).requirements().getFirst();
                long target=Math.max(1,(size*(t==3?50:80)+99)/100);
                ok(r.target().equals(BigInteger.valueOf(target))&&r.complete()==(size>0),"catalog share ceil "+size+"/"+t);
            }
        }
        System.out.println("AchievementRulesExhaustiveTest: "+COUNT+" tiers, "+conditions+" conditions, "+checks+" exact boundary and progression checks passed.");
    }
}

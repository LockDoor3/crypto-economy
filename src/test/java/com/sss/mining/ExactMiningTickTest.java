package com.sss.mining;
import java.math.BigDecimal;

/** Repeat a scaled deposit sequence across stable ticks, config and asset changes, and final worn-out card ticks. */
public final class ExactMiningTickTest {
    public static void main(String[] args) {
        var rates=new ExactMiningTick.Rates(2);
        var product=new ExactMiningTick.Product();
        BigDecimal expected=BigDecimal.ZERO,actual=BigDecimal.ZERO,previousRate=null,previousProduct=null;
        int misses=0;
        for(int tick=0;tick<100_000;tick++){
            int coin=tick<80_001?0:1;
            String value=tick<50_001?"0.333333333333333333":coin==0?"0.50":"0.5000";
            long hash=tick%5000==4999?7:3200;
            var parsed=rates.get(coin,value);
            var delta=product.get(parsed,hash);
            if(delta!=previousProduct)misses++;
            if(tick>0&&tick!=50_001&&tick!=80_001&&parsed!=previousRate)throw new AssertionError("rate reparsed");
            expected=expected.add(new BigDecimal(value).multiply(BigDecimal.valueOf(hash)));
            actual=actual.add(delta);
            if(!actual.equals(expected))throw new AssertionError("scale or precision changed at "+tick);
            previousRate=parsed;previousProduct=delta;
        }
        if(misses!=42)throw new AssertionError("unexpected multiplication count "+misses);
        if(rates.get(0,new String("0.50"))!=rates.get(0,"0.50"))throw new AssertionError("equal reloaded value");
        checkMultiplier();
        System.out.println("100000 production ticks: 3 parsed rates, "+misses+" distinct product calculations; exact cumulative values including scale at every tick. Multiplier, fractional carry and display checks passed.");
    }
    private static void checkMultiplier(){
        var rates=new ExactMiningTick.Rates(9);
        // 96 MH/s ASIC; six GPUs; six cassettes with +speed; and the final fraction of a worn card's tick.
        for(int coin=0;coin<9;coin++)for(long hash:new long[]{9600,145800,639384,7}){
            String base=coin%2==0?"0.333333333333333333":"5000";
            BigDecimal nominal=new BigDecimal(base);
            var acc=new ExactMiningTick.Product();
            var previousWork=new BigDecimal("12345.6789");
            BigDecimal accumulated=previousWork, expected=previousWork;
            for(String s:new String[]{"1.000","2","0.5","100","0.1","0.123456","1"}){
                var multiplier=new BigDecimal(s);
                var rate=rates.get(coin,base,multiplier);
                if(multiplier.compareTo(BigDecimal.ONE)==0&&!rate.equals(nominal))throw new AssertionError("1x changes saved numeric precision");
                var scaled=nominal.multiply(multiplier);
                if(rate.compareTo(scaled)!=0
                        ||rates.get(coin,new String(base),multiplier.setScale(Math.max(multiplier.scale(),7)))!=rate)
                    throw new AssertionError("rate configuration, coin cache or precision changed");
                accumulated=accumulated.add(acc.get(rate,hash));
                expected=expected.add(scaled.multiply(BigDecimal.valueOf(hash)));
                if(accumulated.compareTo(expected)!=0||accumulated.scale()>24)
                    throw new AssertionError("existing work changed or cannot round-trip in saved work");
                if(Yield.hourly(rate,hash).compareTo(Yield.hourly(nominal,hash).multiply(multiplier))!=0)
                    throw new AssertionError("hourly miner forecast disagrees with accrual");
            }
            var carry=new BigDecimal("0.0012345");
            var settled=Yield.split(accumulated.multiply(BigDecimal.valueOf(10000L)).add(carry));
            if(settled.amount().multiply(Yield.DIVISOR).add(settled.remainder())
                    .compareTo(expected.multiply(BigDecimal.valueOf(10000L)).add(carry))!=0)
                throw new AssertionError("preexisting fractional remainder was rescaled");
        }
    }
}

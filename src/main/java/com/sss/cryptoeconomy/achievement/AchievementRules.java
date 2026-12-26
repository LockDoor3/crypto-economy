package com.sss.cryptoeconomy.achievement;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Server-side achievement policy. Values are integer virtual USDT cents, never floating point.
 * Unknown historical values must be supplied as zero/lower bounds, never inferred from current quotes. */
public final class AchievementRules {
    private AchievementRules() {}
    public enum Category { GENERAL, REALTY, SHOP, MINING, EXCHANGE, GAMBLING }
    public enum Tier { COPPER, IRON, GOLD, DIAMOND, NETHERITE }
    public enum Metric {
        WEALTH, BUILDINGS, BUILD_SPENT, ITEMS, CATALOG_SHARE,
        MINING_PAYOUTS, MINING_USDT, TRADES, TRADING_PROFIT, CRYPTO_VALUE, WHOLE_COIN,
        BEST_NET_WIN, ALL_GAMES_ROUNDS, ALL_GAMES_BEST_NET_WIN, BEST_WIN_MULTIPLIER, GAMBLING_TURNOVER
    }
    public record Requirement(Metric metric, BigInteger current, BigInteger target) {
        public Requirement {
            Objects.requireNonNull(metric); Objects.requireNonNull(current); Objects.requireNonNull(target);
            current=current.max(BigInteger.ZERO);
            if(target.signum()<=0) throw new IllegalArgumentException("Positive target required");
        }
        public boolean complete(){return current.compareTo(target)>=0;}
        /** Bounded 0..10000, rounded down, so a displayed 100% is always actually complete. */
        public int progress(){return current.min(target).multiply(BigInteger.valueOf(10_000)).divide(target).intValueExact();}
    }
    public record Card(Category category, Tier tier, List<Requirement> requirements) {
        public Card { requirements=List.copyOf(requirements); if(requirements.isEmpty())throw new IllegalArgumentException("Empty achievement"); }
        public int index(){return category.ordinal()*Tier.values().length+tier.ordinal();}
        public boolean complete(){return requirements.stream().allMatch(Requirement::complete);}
        public int progress(){return requirements.stream().mapToInt(Requirement::progress).min().orElse(0);}
        public boolean unlocked(int earnedMask){return (earnedMask&(1<<index()))!=0;}
    }
    public record Stats(BigInteger wealth, long buildings, BigInteger buildingSpent,
                        long studied, long catalogStudied, long catalogSize, long miningPayouts, BigInteger miningUsdt,
                        long trades, BigInteger tradingProfit, BigInteger cryptoValue, boolean wholeCoin,
                        BigInteger bestNetWin, long minimumGameRounds, BigInteger minimumGameBestNetWin,
                        BigInteger bestWinMultiplierHundredths, BigInteger gamblingTurnover) {
        public Stats {
            Objects.requireNonNull(wealth); Objects.requireNonNull(buildingSpent); Objects.requireNonNull(miningUsdt);
            Objects.requireNonNull(tradingProfit); Objects.requireNonNull(cryptoValue); Objects.requireNonNull(bestNetWin);
            Objects.requireNonNull(minimumGameBestNetWin); Objects.requireNonNull(bestWinMultiplierHundredths);
            Objects.requireNonNull(gamblingTurnover);
        }
        public static Stats empty(){
            var z=BigInteger.ZERO;
            return new Stats(z,0,z,0,0,0,0,z,0,z,z,false,z,0,z,z,z);
        }
    }
    public static final int COUNT=Category.values().length*Tier.values().length;
    private static BigInteger n(long x){return BigInteger.valueOf(x);}
    private static BigInteger usdt(long dollars){return n(dollars).multiply(n(100));}
    private static Requirement r(Metric metric,BigInteger actual,BigInteger target){return new Requirement(metric,actual,target);}
    private static Requirement i(Metric metric,long actual,long target){return r(metric,n(actual),n(target));}
    private static Requirement money(Metric metric,BigInteger actual,long target){return r(metric,actual,usdt(target));}
    private static Requirement catalog(Stats s,int percent){
        // Count distinct currently offered items. Ceiling is needed for odd-sized catalogs.
        BigInteger size=n(Math.max(0,s.catalogSize));
        BigInteger goal=size.multiply(n(percent)).add(n(99)).divide(n(100)).max(BigInteger.ONE);
        BigInteger current=size.signum()==0?BigInteger.ZERO:n(s.catalogStudied).max(BigInteger.ZERO).min(size);
        return r(Metric.CATALOG_SHARE,current,goal);
    }
    public static List<Card> evaluate(Stats s){
        var result=new ArrayList<Card>(COUNT);
        long[] netWorth={2500,50_000,1_000_000,50_000_000,1_000_000_000};
        long[] homes={1,3,5,10,20};
        long[] spent={0,50_000,500_000,2_500_000,50_000_000};
        long[] mining={0,25_000,500_000,20_000_000,500_000_000};
        long[] tradesProfit={0,1000,50_000,1_000_000};
        long[] crypto={0,25_000,500_000,25_000_000};
        for(var category:Category.values()) for(var tier:Tier.values()){
            int t=tier.ordinal();
            List<Requirement> req=switch(category){
                case GENERAL -> List.of(money(Metric.WEALTH,s.wealth,netWorth[t]));
                case REALTY -> t==0?List.of(i(Metric.BUILDINGS,s.buildings,homes[t])):
                    List.of(i(Metric.BUILDINGS,s.buildings,homes[t]),money(Metric.BUILD_SPENT,s.buildingSpent,spent[t]));
                case SHOP -> t<3?List.of(i(Metric.ITEMS,s.studied,new long[]{5,25,100}[t])):
                    List.of(catalog(s,t==3?50:80));
                case MINING -> t==0?List.of(i(Metric.MINING_PAYOUTS,s.miningPayouts,1)):
                    List.of(money(Metric.MINING_USDT,s.miningUsdt,mining[t]));
                case EXCHANGE -> t==0?List.of(i(Metric.TRADES,s.trades,1)):
                    t==4?List.of(i(Metric.WHOLE_COIN,s.wholeCoin?1:0,1)):
                    List.of(money(Metric.TRADING_PROFIT,s.tradingProfit,tradesProfit[t]),
                        money(Metric.CRYPTO_VALUE,s.cryptoValue,crypto[t]));
                case GAMBLING -> switch(t){
                    case 0 -> List.of(money(Metric.BEST_NET_WIN,s.bestNetWin,100));
                    case 1 -> List.of(money(Metric.BEST_NET_WIN,s.bestNetWin,20_000),i(Metric.ALL_GAMES_ROUNDS,s.minimumGameRounds,1));
                    case 2 -> List.of(money(Metric.BEST_NET_WIN,s.bestNetWin,100_000),i(Metric.ALL_GAMES_ROUNDS,s.minimumGameRounds,10));
                    case 3 -> List.of(money(Metric.ALL_GAMES_BEST_NET_WIN,s.minimumGameBestNetWin,1_000_000),
                        r(Metric.BEST_WIN_MULTIPLIER,s.bestWinMultiplierHundredths,n(10_000)));
                    default -> List.of(money(Metric.GAMBLING_TURNOVER,s.gamblingTurnover,2_500_000_000L),
                        r(Metric.BEST_WIN_MULTIPLIER,s.bestWinMultiplierHundredths,n(25_000)));
                };
            };
            result.add(new Card(category,tier,req));
        }
        return List.copyOf(result);
    }
    /** Legacy builds could award isolated high tiers. Only a continuous prefix is valid. */
    public static int sequentialMask(int raw){
        int result=0;
        for(Category category:Category.values()){
            int shift=category.ordinal()*5, bits=(raw>>>shift)&31;
            for(int tier=0;tier<5&&(bits&(1<<tier))!=0;tier++)result|=1<<(shift+tier);
        }
        return result;
    }
    public static int grantThrough(int earnedMask,Category category,Tier tier){
        return sequentialMask(earnedMask)|(((1<<(tier.ordinal()+1))-1)<<(category.ordinal()*5));
    }
    public static boolean prerequisite(int mask,Category category,Tier tier){
        int prior=(1<<tier.ordinal())-1;
        return ((mask>>>(category.ordinal()*5))&prior)==prior;
    }
    /** Earned prefixes are permanent. Later tiers require their own conditions AND prior earned tiers. */
    public static int advance(int earnedMask,List<Card> cards){
        int next=sequentialMask(earnedMask);
        for(Card c:cards)if(c.complete()&&prerequisite(next,c.category(),c.tier()))next|=1<<c.index();
        return next;
    }
}

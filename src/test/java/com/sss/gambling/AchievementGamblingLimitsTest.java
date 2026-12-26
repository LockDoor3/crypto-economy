package com.sss.gambling;
import java.math.BigInteger;
import static com.sss.gambling.GamblingNetwork.*;
/** Checks that the diamond requirements do not exceed default virtual-game payout limits. */
public final class AchievementGamblingLimitsTest {
 private static long maxProfit(long paid,long stake){return paid-stake;}
 private static void ok(long result,String game){if(result<100_000_000L)throw new AssertionError(game+" cannot reach 1M net USDT");}
 public static void main(String[] args){
    var limits=new Limits(9500,100,1_000_000_000L,5000,255);int rtp=limits.rtp();
    long s=GamblingWagers.maximum(limits,CRASH,0,null);
    ok(maxProfit(GamblingRules.multiply(s,GamblingRules.CRASH_MAX_MULTIPLIER,100),s),"Crash");
    long roulette=0;for(int c=0;c<GamblingRules.ROULETTE_CHOICES;c++){s=GamblingWagers.maximum(limits,ROULETTE,c,null);long p=GamblingRules.roulettePayout(s,rtp,c);if(p<=GamblingRules.cappedPayout(s,limits.rouletteCap(),100))roulette=Math.max(roulette,maxProfit(p,s));}ok(roulette,"Roulette");
    s=GamblingWagers.maximum(limits,UPGRADER,0,null);ok(maxProfit(GamblingRules.upgradePayoutLimit(s,rtp),s),"Upgrader");
    long mines=0;for(int c=1;c<GamblingRules.MINE_CELLS;c++){s=GamblingWagers.maximum(limits,MINES,c,null);mines=Math.max(mines,maxProfit(GamblingRules.minesPayout(s,c,GamblingRules.MINE_CELLS-c,rtp),s));}ok(mines,"Mines");
    long cases=0;for(int c=0;c<CasesRules.Difficulty.ALL.size();c++){s=GamblingWagers.maximum(limits,CASES,c,null);cases=Math.max(cases,maxProfit(GamblingRules.multiply(s,CasesRules.Difficulty.ALL.get(c).drops.get(CasesRules.SUPREME).multiplier(),100),s));}ok(cases,"Cases");
    s=GamblingWagers.maximum(limits,SLOTS,0,null);ok(Math.multiplyExact(s,SlotsRules.MAX_WIN-1L),"Slots cap");
    s=GamblingWagers.maximum(limits,LOTTERY,0,null);ok(Math.multiplyExact(s,LotteryRules.Type.LUCKY.maximum-1L),"Lottery");
    s=PlinkoRules.maximumStake(limits.max(),BigInteger.valueOf(limits.max()),16,3,false);ok(maxProfit(PlinkoRules.payout(s,PlinkoRules.units(16,3,0)),s),"Plinko");
    if(GamblingRules.CRASH_MAX_MULTIPLIER<25000)throw new AssertionError("250x requirement exceeds every cap");
    System.out.println("AchievementGamblingLimitsTest passed: all eight default payout ceilings support 1M net");
 }
}

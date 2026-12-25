package com.sss.cryptoeconomy.achievement;

import java.math.BigInteger;
import java.util.HashSet;

public final class AchievementRulesTest {
  private static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
  private static BigInteger n(long n){return BigInteger.valueOf(n);}
  public static void main(String[] args){
    var empty=AchievementRules.evaluate(AchievementRules.Stats.empty());
    check(empty.size()==30,"30 stable cards");
    check(new HashSet<>(empty.stream().map(AchievementRules.Card::index).toList()).size()==30,"distinct stable bits");
    check(AchievementRules.advance(0,empty)==0,"new player gets nothing");
    var rich=new AchievementRules.Stats(n(100_000_000_000L),20,n(5_000_000_000L),100,81,101,
        1,n(50_000_000_000L),1,n(100_000_000),n(2_500_000_000L),true,
        n(100_000_000),10,n(100_000_000),n(25_000),n(250_000_000_000L));
    var all=AchievementRules.evaluate(rich);
    int mask=AchievementRules.advance(0,all);
    check(mask==(1<<30)-1,"all exact boundaries complete");
    check(AchievementRules.advance(mask,empty)==mask,"spending and changed conditions never revoke");
    var partial=new AchievementRules.Stats(n(249_999),3,n(4_999_999),100,80,101,
        1,n(2_499_999),1,n(100_000),n(2_499_999),false,
        n(10_000_000),9,n(99_999_999),n(10_000),n(250_000_000_000L));
    var cards=AchievementRules.evaluate(partial);
    check(!cards.get(0).complete()&&cards.get(0).progress()==9999,"cent threshold exact");
    check(!cards.get(6).complete()&&cards.get(6).requirements().get(0).complete(),"realty AND");
    check(!cards.get(14).complete()&&cards.get(13).complete(),"catalog ceiling");
    check(!cards.get(16).complete(),"mining cent threshold");
    check(!cards.get(21).complete()&&cards.get(21).requirements().get(0).complete(),"exchange AND");
    check(!cards.get(27).complete()&&cards.get(27).requirements().get(0).complete(),"gold gambling both requirements");
    check(!cards.get(28).complete()&&cards.get(28).requirements().get(1).complete(),"diamond gambling both requirements");
    check(!cards.get(29).complete()&&cards.get(29).requirements().get(0).complete(),"netherite gambling both requirements");
    var ex=AchievementRules.Category.EXCHANGE;
    var netherite=AchievementRules.Tier.NETHERITE;
    int skipped=1<<24, copper=1<<20;
    check(AchievementRules.sequentialMask(copper|skipped)==copper,"migrate invalid isolated netherite");
    check(AchievementRules.advance(copper|skipped,cards)==AchievementRules.advance(copper,cards),"legacy gap cannot survive");
    var owns=new AchievementRules.Stats(n(0),0,n(0),0,0,0,0,n(0),1,n(0),n(0),true,n(0),0,n(0),n(0),n(0));
    check(AchievementRules.advance(0,AchievementRules.evaluate(owns))==copper,"entire supply without prior tiers grants copper only");
    check(!AchievementRules.prerequisite(copper,ex,netherite),"diamond is required");
    check(AchievementRules.grantThrough(0,ex,netherite)==31<<20,"admin grant retains ordered prerequisites");
    for(int bits=0;bits<32;bits++){int fixed=AchievementRules.sequentialMask(bits<<20)>>>20;
      check((fixed&(fixed+1))==0&&(fixed&bits)==fixed,"legacy gap repair "+bits);}
    System.out.println("AchievementRulesTest passed ordered progression and migrations");
  }
}

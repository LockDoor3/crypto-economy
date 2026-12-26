package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules;
import static com.sss.cryptoeconomy.achievement.AchievementRules.*;
import java.math.BigInteger;

/** Cent, item and rounding boundaries, plus replay after spending or shrinking the catalogue. */
public final class GeneralShopAchievementAuditTest {
    private static final BigInteger Z=BigInteger.ZERO;
    private static int checks;
    private static void must(boolean v,String s){checks++;if(!v)throw new AssertionError(s);}
    private static Stats stats(long wealth,long count,long offered,long size){
        return new Stats(BigInteger.valueOf(wealth),0,Z,count,offered,size,0,Z,0,Z,Z,false,Z,0,Z,Z,Z);
    }
    private static int bits(int mask,Category which){return (mask>>>(which.ordinal()*5))&31;}
    private static int earned(int old,Stats s){return AchievementRules.advance(old,AchievementRules.evaluate(s));}
    public static void main(String[] args){
        long[] dollars={2500,50_000,1_000_000,50_000_000,1_000_000_000};
        for(int i=0;i<5;i++)for(int delta=-1;delta<=1;delta++){
            long cents=100*dollars[i]+delta;
            int mask=earned(0,stats(cents,0,0,0));
            int goal=(1<<(i+(delta<0?0:1)))-1;
            must(bits(mask,Category.GENERAL)==goal,"wealth "+cents+" cents");
            must(bits(mask,Category.SHOP)==0,"independent wallet");
            must(earned(mask,Stats.empty())==mask,"wealth loss never revokes");
        }
        int[] counts={5,25,100};
        for(int i=0;i<3;i++)for(int delta=-1;delta<=1;delta++){
            int n=counts[i]+delta,mask=earned(0,stats(0,n,0,0));
            must(bits(mask,Category.SHOP)==(1<<(i+(delta<0?0:1)))-1,"distinct item count "+n);
            must(bits(mask,Category.GENERAL)==0,"independent research");
            must(earned(mask,Stats.empty())==mask,"unlearn never revokes");
        }
        for(int size=0;size<=1501;size++){
            for(int percent:new int[]{50,80}){
                long need=(size*percent+99L)/100;
                for(int delta=-1;delta<=1;delta++){
                    long owned=need+delta;
                    Stats s=stats(0,100,owned,size);
                    var card=AchievementRules.evaluate(s).get(10+(percent==50?3:4));
                    boolean expected=size>0&&owned*100>=size*percent;
                    must(card.complete()==expected,"catalogue "+owned+"/"+size+" @"+percent);
                    must((card.progress()==10_000)==expected,"100% must mean complete");
                }
            }
        }
        int earned=earned(0,stats(0,100,81,101));
        must(bits(earned,Category.SHOP)==31,"ceiling(101*0.8)=81");
        must(earned(earned,stats(0,100,81,200))==earned,"catalogue expansion preserves earned rewards");
        must(bits(earned(0,stats(0,99,81,101)),Category.SHOP)==3,"no higher award without 100 studies");
        for(var c:new Category[]{Category.GENERAL,Category.SHOP})for(int raw=0;raw<32;raw++){
            int migrated=bits(AchievementRules.sequentialMask(raw<<(5*c.ordinal())),c);
            must((migrated & (migrated+1))==0 && (migrated & raw)==migrated,"strip orphaned legacy tiers");
            must(bits(earned(migrated<<(5*c.ordinal()),Stats.empty()),c)==migrated,"migrated prefix stable");
        }
        System.out.println("GeneralShopAchievementAuditTest: "+checks+" checks passed.");
    }
}

package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules;
import com.sss.cryptoeconomy.achievement.AchievementRules.Card;
import com.sss.cryptoeconomy.achievement.AchievementRules.Category;
import com.sss.cryptoeconomy.achievement.AchievementRules.Metric;
import com.sss.cryptoeconomy.achievement.AchievementRules.Requirement;
import com.sss.cryptoeconomy.achievement.AchievementRules.Tier;
import java.math.BigInteger;
import java.util.List;

/** Native client text model on the real Minecraft classpath; requires no world or graphics context. */
public final class AchievementDetailPanelTest {
    private static int checked;
    private static void check(boolean ok, String which) {
        checked++;
        if (!ok) throw new AssertionError("detail inspector: " + which + " (case " + checked + ")");
    }
    private static BigInteger n(long v) { return BigInteger.valueOf(v); }
    private static final boolean[] BOOLS = {false, true};

    public static void main(String[] args) {
        var cards = AchievementRules.evaluate(AchievementRules.Stats.empty());
        for(String text:List.of("Reward: Netherite theme","Reward: Labor: 2 / 5 / 25 / 65 / 140 USDT per block",
                "\u041d\u0430\u0433\u0440\u0430\u0434\u0430: +32 \u043a\u0430\u0440\u0442\u044b \u0441\u043a\u043e\u0440\u043e\u0441\u0442\u0438"))
            for(int width:new int[]{85,120,145,260,490}){
                var parts=AchievementDetailPanel.splitReward(text,width,v->v.length()*6);
                check(String.join(" ",parts).equals(text),"wrapping keeps entire reward");
                check(parts.length==(text.length()*6<=width?1:2),"wrap only if needed");
                if(width>=160)for(String line:parts)check(line.length()*6<=width,"wide reward fits without shrinking");
            }
        for(int n=1;n<=2;n++)for(int notes=0;notes<=2;notes++)for(int lines=1;lines<=2;lines++)
            check(AchievementDetailPanel.rewardMinHeight(n,notes,lines)>=24+n*10+4+(notes+lines)*10+4,"footer reserve includes conditions and status");
        check(AchievementDetailPanel.rewardColor(true)!=AchievementDetailPanel.rewardColor(false),"reward contrast for both themes");
        for (var card : cards) for (boolean earned : BOOLS) for (boolean priorEarned : BOOLS) {
            var m = AchievementDetailPanel.model(card, earned, priorEarned, true);
            check(m.earned == earned, "do not infer permanent state from current balance");
            check((m.status != null) == (earned || !priorEarned), "durable award or prerequisite note");
            check((m.reward != null) == (card.tier() == Tier.NETHERITE), "category-specific reward scope");
            check((m.caveat != null) == (card.category() == Category.MINING && card.tier() != Tier.COPPER),
                "legacy exchange rates only affect mining value objectives");
            check(m.percentage.value.getString().equals("0%"), "zero current progress, even if earned");
            check(m.rows.length == card.requirements().size(), "all conditions have their own row");
            check(m.title.value.getSiblings().get(m.title.value.getSiblings().size()-1).getStyle().getColor().getValue()
                ==(AchievementTierColors.argb(card.tier())&0xffffff),"material title color even when locked");
        }
        var almost = new Requirement(Metric.WEALTH,n(9_999_999),n(10_000_000));
        var done = new Requirement(Metric.ITEMS,n(40),n(32));
        var m = AchievementDetailPanel.model(new Card(Category.GENERAL,Tier.NETHERITE,List.of(almost,done)),true,true,false);
        check(m.percentage.value.getString().equals("99.99%"), "lesser AND condition, not rounded up");
        check(m.rows[0].fraction().value.getString().equals("99,999.99 / 100,000 USDT"), "show exact cents, suffix only once");
        check(m.rows[1].fraction().value.getString().equals("40 / 32"), "do not hide over-target counts");
        check(m.rows[0].compactFraction().value.getString().equals("\u224899.9k / 100k USDT"), "mark an approximate amount as such");
        check(m.rows[1].progress() == 10_000, "bar clamps to the available track");
        var russian=AchievementDetailPanel.model(new Card(Category.GENERAL,Tier.NETHERITE,List.of(almost,done)),true,true,false,java.util.Locale.forLanguageTag("ru-RU"));
        check(russian.percentage.value.getString().equals("99,99%"),"Russian decimal percentage");
        check(russian.rows[0].fraction().value.getString().equals("99.999,99 / 100.000 USDT"),"Russian thousands and fractional separators");
        check(russian.rows[0].compactFraction().value.getString().equals("\u224899,9k / 100k USDT"),"localized compact decimal");
        var cents = new Requirement(Metric.WEALTH,n(100_000_050),n(200_000_000));
        var centsModel=AchievementDetailPanel.model(new Card(Category.GENERAL,Tier.GOLD,List.of(cents)),false,true,false);
        check(centsModel.rows[0].fraction().value.getString().equals("1,000,000.50 / 2,000,000 USDT"),"preserve fractional cent precision");
        var huge = new Requirement(Metric.GAMBLING_TURNOVER,BigInteger.TEN.pow(126),n(250_000_000_000L));
        var mm = AchievementDetailPanel.model(new Card(Category.GAMBLING,Tier.NETHERITE,List.of(huge)),false,false,false);
        check(mm.percentage.value.getString().equals("100%") && !mm.earned && mm.status != null, "objective met does not give a skipped tier");
        check(mm.rows[0].compactFraction().value.getString().equals("10e123 / 2.5B USDT"), "huge amounts do not overflow");
        var times = new Requirement(Metric.BEST_WIN_MULTIPLIER,n(12_536),n(25_000));
        var bet = AchievementDetailPanel.model(new Card(Category.GAMBLING,Tier.NETHERITE,List.of(times)),false,true,false);
        check(bet.rows[0].fraction().value.getString().equals("125.36\u00d7 / 250\u00d7"), "multipliers are stored in hundredths, not USDT");
        System.out.println("Achievement detail inspector: " + checked + " model checks passed");
    }
}


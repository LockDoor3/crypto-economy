package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules.Tier;

/** One palette for badge, tier labels, milestone bars and detail headers. */
final class AchievementTierColors {
    private AchievementTierColors(){}
    private static final int[] ARGB={0xffc78a60,0xffc9d0d5,0xffffd063,0xff65dbe7,0xffb788e6};
    static int argb(Tier tier){return ARGB[tier.ordinal()];}
    static int argb(int index){return ARGB[index];}
}

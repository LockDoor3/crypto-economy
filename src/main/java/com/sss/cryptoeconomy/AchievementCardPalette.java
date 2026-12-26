package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules.Tier;
import com.sss.cryptoeconomy.client.EconomyStyle;

/** Achievement surfaces borrow the selected theme's lightness, never its hue.
 * The actual earned material controls the chrome and the shared icon/halo tint. */
final class AchievementCardPalette {
    private AchievementCardPalette(){}
    static boolean bright(Tier tier,int milestones,boolean earned){
        return tier==null?milestones>0:earned;
    }
    static int tint(EconomyStyle.Palette p,Tier tier,int milestones,boolean earned){
        if(!bright(tier,milestones,earned))return neutral(p.muted());
        return tier==null?AchievementTierColors.argb(Math.max(1,Math.min(5,milestones))-1):AchievementTierColors.argb(tier);
    }
    private static int level(int argb){
        return Math.round(.2126f*(argb>>>16&255)+.7152f*(argb>>>8&255)+.0722f*(argb&255));
    }
    private static int neutral(int argb){
        int l=level(argb);return 0xff000000|l*0x010101;
    }
    private static float unit(float value){return value>0?Math.min(value,1f):0f;}
    // Work in chroma around the neutral luminance instead of mixing a bright tier into
    // the already-colored global button. Keep even copper text readable on a hovered face.
    private static int shade(int tint,int lightness,float strength){
        int reference=level(tint),color=0xff000000;
        for(int shift=0;shift<=16;shift+=8){
            int c=Math.round(lightness+strength*((tint>>>shift&255)-reference));
            color|=Math.max(0,Math.min(255,c))<<shift;
        }
        return color;
    }
    static int face(EconomyStyle.Palette p,int tint,boolean bright,float hover,float flash){
        float h=unit(hover),f=unit(flash);
        int base=Math.max(22,Math.min(37,level(p.button())));
        int lightness=base+Math.round(bright?4*h+4*f:2*h);
        return shade(tint,lightness,bright?.24f+.10f*h+.04f*f:0f);
    }
    static int edge(EconomyStyle.Palette p,int tint,boolean bright,float hover,float flash,float preview){
        int edge=EconomyStyle.mix(neutral(p.border()),tint,bright?.34f+unit(hover)*.38f+unit(flash)*.18f:.12f+unit(hover)*.28f);
        return EconomyStyle.mix(edge,bright?tint:neutral(p.text()),unit(preview)*(bright?.30f:.18f));
    }
    static int depth(EconomyStyle.Palette p,int tint,boolean bright){
        int base=Math.min(25,level(p.inset())+(bright?7:3));
        return shade(tint,base,bright?.12f:0f);
    }
}

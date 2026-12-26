package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules.Category;
import com.sss.cryptoeconomy.client.EconomyStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The Choose Apps artwork shares the achievement glyph UVs, not its darker tinted plate.
 * One cached native mask blit per visible tile; no additional particles, geometry, or textures. */
final class LaptopAppGlyphGlow {
    private static final Category[] GLYPHS={
        Category.EXCHANGE,Category.GAMBLING,Category.MINING,Category.SHOP,Category.REALTY
    };
    static final int SHOW_MS=210,CLICK_ATTACK_MS=58,CLICK_RELEASE_MS=270,AMBIENT_MS=2800;
    private static final long NEVER=Long.MIN_VALUE;
    private long openedAt=NEVER,pressedAt=NEVER;

    static Category glyph(int app){return GLYPHS[app];}
    private static float unit(float value){return value>0?Math.min(value,1f):0f;}
    private static float smooth(float value){
        float s=unit(value);return s*s*(3f-2f*s);
    }
    void reset(){openedAt=pressedAt=NEVER;}
    void press(long now){pressedAt=now;}

    float appearance(long now){
        if(openedAt==NEVER)openedAt=now;
        return smooth((now-openedAt)/(float)SHOW_MS);
    }
    // A real navigation button departs after ~85 ms. Peak before departure without delaying it.
    float flash(long now){
        if(pressedAt==NEVER)return 0f;
        long age=now-pressedAt;
        if(age<0||age>=CLICK_ATTACK_MS+CLICK_RELEASE_MS)return 0f;
        return age<CLICK_ATTACK_MS?smooth(age/(float)CLICK_ATTACK_MS)
                :smooth((CLICK_ATTACK_MS+CLICK_RELEASE_MS-age)/(float)CLICK_RELEASE_MS);
    }
    // Barely perceptible resting breath; no unstable per-frame randomization or icon scaling.
    static float hover(float motion,long now,int app){
        float phase=(Math.floorMod(now,AMBIENT_MS)+Math.floorMod(app*487,AMBIENT_MS))%AMBIENT_MS/(float)AMBIENT_MS;
        float breath=.014f+.072f*smooth(1f-Math.abs(2f*phase-1f));
        return breath+(1f-breath)*unit(motion);
    }
    static int glowTint(int appAccent){return EconomyStyle.mix(appAccent,0xffffffff,.52f);}

    // CoinAtlas aligns the shipped Realty artwork to the common frame: same extent,
    // but its original y=18 rather than 14 in 256x256 source units. Only the sampled icon
    // receives that correction; the native fallback still uses the original UVs.
    static float sampledYOffset(int app,int size,boolean sampled){
        return app==4&&sampled?-(size/64f):0f;
    }

    void draw(GuiGraphicsExtractor graphics,int x,int y,int size,int app,int accent,float currentHover,
              boolean active,boolean sampled,long now){
        if(!active){reset();return;}
        float visibility=appearance(now);
        // Keep the existing reduced-flash setting, mask sampling, and alpha policy. On light
        // themes the mask is intentionally fainter, like the existing launcher divider.
        boolean light=EconomyStyle.theme().light();
        float animatedHover=com.sss.gambling.GamblingTheme.reducedGlow()?unit(currentHover):hover(currentHover,now,app);
        float offset=sampledYOffset(app,size,sampled);
        if(offset!=0){graphics.pose().pushMatrix();graphics.pose().translate(0f,offset);}
        try{
            AchievementGlyphGlow.draw(graphics,glyph(app),x,y,size,glowTint(accent),animatedHover,flash(now),
                    visibility*(light?.65f:1f));
        }finally{if(offset!=0)graphics.pose().popMatrix();}
    }
}

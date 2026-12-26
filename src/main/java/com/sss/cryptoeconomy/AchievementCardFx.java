package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.client.GuiMesh;
import com.sss.gambling.GamblingTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Tiny Cases-style lights, plus outward emitters at the Netherite badge itself. */
final class AchievementCardFx {
    private static final int VERTICES_PER_MOTE = 32;
    private static final float DIAGONAL = .70710678f;

    private AchievementCardFx() {}

    static float clickEnvelope(long ageMillis) { return AchievementCardMotion.click(ageMillis); }

    /**
     * Pass the rounded card face (without its drop shadow). Render before glyph and captions;
     * analytic insets keep all motes inside, including the rounded corners.
     */
    static void draw(GuiGraphicsExtractor g, int x, int y, int width, int height, int tint, int tierIndex,
                     int seed, long nowMillis, long clickAgeMillis, float hover) {
        draw(g, x, y, width, height, tint, tierIndex, seed, nowMillis, clickAgeMillis, hover, 1f, 0, x, y, 0);
    }

    static void draw(GuiGraphicsExtractor g, int x, int y, int width, int height, int tint, int tierIndex,
                     int seed, long nowMillis, long clickAgeMillis, float hover, float visibility) {
        draw(g,x,y,width,height,tint,tierIndex,seed,nowMillis,clickAgeMillis,hover,visibility,0,x,y,0);
    }

    static void draw(GuiGraphicsExtractor g,int x,int y,int width,int height,int tint,int tierIndex,
                     int seed,long nowMillis,long clickAgeMillis,float hover,float visibility,
                     int category,int iconX,int iconY,int iconSize) {
        draw(g,x,y,width,height,tint,tierIndex,seed,nowMillis,clickAgeMillis,hover,visibility,
                category,iconX,iconY,iconSize,nowMillis);
    }

    static void draw(GuiGraphicsExtractor g,int x,int y,int width,int height,int tint,int tierIndex,
                     int seed,long nowMillis,long clickAgeMillis,float hover,float visibility,
                     int category,int iconX,int iconY,int iconSize,long risingMillis) {
        if (width <= 2 * AchievementCardMotion.INSET || height <= 2 * AchievementCardMotion.INSET
                || !(visibility > 0) || GamblingTheme.reducedGlow()) return;
        int budget = AchievementCardMotion.budget(tierIndex);
        int badgeBudget=iconSize>=9?AchievementCardMotion.badgeBudget(tierIndex):0;
        int vertices=(budget+badgeBudget)*VERTICES_PER_MOTE;
        float risingRadius=AchievementCardMotion.risingRadius(width,height,tierIndex);
        int ink = EconomyStyle.mix(tint, 0xfffff6ec, .25f);
        int clear = ink & 0x00ffffff;
        float click = clickEnvelope(clickAgeMillis);
        GuiMesh mesh = null;
        for (int i = 0; i < budget; i++) {
            float phase = AchievementCardMotion.phase(risingMillis, seed, i,tierIndex);
            int alpha = Math.round(AchievementCardMotion.energy(phase, hover, click, visibility, tierIndex));
            if (alpha < 1) continue;
            if (mesh == null) mesh = GuiMesh.colored(g, vertices);
            float cx = x + AchievementCardMotion.laneX(seed, i, width,tierIndex);
            float cy = y + AchievementCardMotion.laneY(phase, height);
            // Subpixel soft centers and feathered auras, like Possible Drops. Both use a
            // four-quad octagonal fan: no per-particle allocation, trigonometry, or draw submission.
            float radius = risingRadius * (.87f + (i % 3) * .065f);
            disc(mesh, cx, cy, radius, clear | ((alpha / 3) << 24), clear);
            disc(mesh, cx, cy, radius * .44f, clear | (alpha << 24), clear);
        }
        // A separate, low-alpha stream originates on the actual badge outline and
        // disperses outwards. Render it behind the badge using the same mesh.
        for(int i=0;i<badgeBudget;i++){
            float phase=AchievementCardMotion.badgePhase(nowMillis,seed,i);
            float radius=AchievementCardMotion.badgeMoteRadius(iconSize,i);
            long point=AchievementCardMotion.badgePoint(category,iconX-x,iconY-y,iconSize,seed,i,phase);
            float cx=AchievementCardMotion.pointX(point),cy=AchievementCardMotion.pointY(point);
            float fade=AchievementCardMotion.clipFade(cx,cy,width,height,radius)
                    *AchievementCardMotion.overlapFade(cx,cy,radius,width,height,seed,risingMillis,tierIndex,risingRadius);
            int alpha=Math.round(AchievementCardMotion.badgeEnergy(phase,hover,click,visibility)*fade);
            if(alpha<1)continue;
            if(mesh==null)mesh=GuiMesh.colored(g,vertices);
            disc(mesh,x+cx,y+cy,radius,clear|((alpha/3)<<24),clear);
            disc(mesh,x+cx,y+cy,radius*.48f,clear|(alpha<<24),clear);
        }
        if (mesh != null) mesh.draw();
    }

    private static void disc(GuiMesh m, float x, float y, float r, int inner, int outer) {
        float d = r * DIAGONAL;
        // Walk counter-clockwise in screen coordinates to match native GUI winding.
        m.quad(x,y,inner, x+r,y,outer, x+d,y-d,outer, x,y-r,outer);
        m.quad(x,y,inner, x,y-r,outer, x-d,y-d,outer, x-r,y,outer);
        m.quad(x,y,inner, x-r,y,outer, x-d,y+d,outer, x,y+r,outer);
        m.quad(x,y,inner, x,y+r,outer, x+d,y+d,outer, x+r,y,outer);
    }
}

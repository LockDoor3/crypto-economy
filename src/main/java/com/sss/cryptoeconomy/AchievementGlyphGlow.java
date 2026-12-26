package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.achievement.AchievementRules.Category;
import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.gambling.GamblingTheme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Soft glow of the bright interior symbol, not the tile's rounded outer border.
 * The standalone RGBA masks carry preblurred, white alpha for the original glyph at
 * the exact same 256-pixel UVs. One ordinary native blit; no runtime blur or shader state.
 */
final class AchievementGlyphGlow {
    private AchievementGlyphGlow() {}
    private static final int SOURCE_SIZE=256;
    private static final Identifier[] MASKS={
            id("wallet"),id("realty"),id("shop"),
            id("mining_payouts"),id("exchange"),id("gambling")};
    private static Identifier id(String name){
        return Identifier.fromNamespaceAndPath(CryptoEconomy.ID,
                "textures/gui/achievement_glyph_glows/"+name+".png");
    }
    static Identifier mask(Category category){return MASKS[category.ordinal()];}
    private static float unit(float value){return value>0?Math.min(value,1f):0f;}
    static int opacity(int tint,float hover,float flash,float visibility,boolean reduced){
        // Motion.hover already eases toward its target in real time (46 ms time constant).
        // Keep only a trace at rest; on hover reach the approved luminous glyph.
        // AchievementCardMotion.click is a separate 500 ms smooth in/out pulse.
        float resting=.06f+.76f*unit(hover);
        float strength=(resting+(.96f-resting)*unit(flash))*unit(visibility);
        if(reduced)strength*=.55f;
        return Math.round((tint>>>24)*strength);
    }
    /** Draw after the source icon with exactly the same origin, size, UV and palette tint. */
    static void draw(GuiGraphicsExtractor g,Category c,int x,int y,int size,int tint,
                     float hover,float flash,float visibility){
        if(size<9||!(visibility>0))return;
        int alpha=opacity(tint,hover,flash,visibility,GamblingTheme.reducedGlow());
        if(alpha<=0)return;
        g.blit(RenderPipelines.GUI_TEXTURED,mask(c),x,y,0f,0f,size,size,
                SOURCE_SIZE,SOURCE_SIZE,SOURCE_SIZE,SOURCE_SIZE,EconomyStyle.alpha(tint,alpha));
    }
}

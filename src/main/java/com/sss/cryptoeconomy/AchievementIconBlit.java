package com.sss.cryptoeconomy;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

/** Draw an isolated 256px glyph or its preblurred alpha mask at identical UVs.
 * Scope legacy shader modulation; labels and subsequent widgets retain their tint. */
final class AchievementIconBlit {
    private AchievementIconBlit() {}
    static void draw(GuiGraphics g,ResourceLocation id,int x,int y,int size,int tint){
        g.flush();
        float[] old=RenderSystem.getShaderColor();
        float r=old[0],gr=old[1],b=old[2],a=old[3];
        boolean blend=GL11.glIsEnabled(GL11.GL_BLEND);
        RenderSystem.enableBlend();
        if(!blend)RenderSystem.defaultBlendFunc();
        try {
            RenderSystem.setShaderColor((tint>>>16&255)/255f,(tint>>>8&255)/255f,(tint&255)/255f,(tint>>>24)/255f);
            g.blit(id,x,y,size,size,0f,0f,256,256,256,256);
        } finally {
            RenderSystem.setShaderColor(r,gr,b,a);
            if(!blend)RenderSystem.disableBlend();
        }
    }
}
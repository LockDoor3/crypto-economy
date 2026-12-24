package com.sss.gambling;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import com.mojang.blaze3d.platform.cursor.CursorType;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix3x2fStack;

/** Delegates native EditBox glyph placement, selection, cursor and IME overlay to the active GUI. */
final class GamblingInputGraphics extends GuiGraphicsExtractor {
    private final GuiGraphicsExtractor target;
    private final GamblingPalette theme;
    private final boolean empty;
    GamblingInputGraphics(GuiGraphicsExtractor target,GamblingPalette theme,boolean empty){
        super(Minecraft.getInstance(),new GuiRenderState(),0,0);
        this.target=target;this.theme=theme;this.empty=empty;
    }
    private int ink(int color){return empty?theme.secondaryText():color;}
    @Override public Matrix3x2fStack pose(){return target.pose();}
    @Override public void text(Font font,String text,int x,int y,int color,boolean shadow){target.text(font,text,x,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(ink(color)),false);}
    @Override public void text(Font font,FormattedCharSequence text,int x,int y,int color,boolean shadow){target.text(font,text,x,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(ink(color)),false);}
    @Override public void text(Font font,Component text,int x,int y,int color,boolean shadow){target.text(font,text,x,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(ink(color)),false);}
    @Override public void text(Font font,Component text,int x,int y,int color){target.text(font,text,x,y,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(ink(color)),false);}
    @Override public void fill(int x,int y,int r,int b,int color){target.fill(x,y,r,b,theme.text);}
    @Override public void fill(RenderPipeline pipeline,int x,int y,int r,int b,int color){target.fill(pipeline,x,y,r,b,color);}
    @Override public void textHighlight(int x,int y,int r,int b,boolean invert){target.fill(x,y,r,b,GamblingMesh.alpha(theme.accent,48));}
    @Override public void requestCursor(CursorType type){target.requestCursor(type);}
    @Override public void setPreeditOverlay(Renderable overlay){target.setPreeditOverlay(overlay);}
    @Override public void enableScissor(int x,int y,int r,int b){target.enableScissor(x,y,r,b);}
    @Override public void disableScissor(){target.disableScissor();}
}

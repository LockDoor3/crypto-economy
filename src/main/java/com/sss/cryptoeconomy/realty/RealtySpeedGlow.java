package com.sss.cryptoeconomy.realty;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;

/** Small, antialiased inner halo: no filled overlay, scissor, framebuffer, or world rendering. */
final class RealtySpeedGlow {
    private static final int SEGMENTS=8, POINTS=4*(SEGMENTS+1);
    private static final float[] NX=new float[POINTS], NY=new float[POINTS];
    static {
        for(int i=0;i<POINTS;i++){
            int corner=i/(SEGMENTS+1);
            double angle=(corner-1+(i%(SEGMENTS+1))/(double)SEGMENTS)*Math.PI/2;
            NX[i]=(float)Math.cos(angle);NY[i]=(float)Math.sin(angle);
        }
    }

    // Same corner radii as EconomyStyle.panel: PANEL (9) or compact BUTTON (6).
    static float radius(int width,int height){return Math.min(Math.min(width,height)/2f,Math.min(width,height)>=30?9:6);}
    private static float x(RealtySpeedLayout.Card view,float radius,float inset,int i){
        int corner=i/(SEGMENTS+1);
        return view.x()+(corner<2?view.width()-radius:radius)+NX[i]*Math.max(0,radius-inset);
    }
    private static float y(RealtySpeedLayout.Card view,float radius,float inset,int i){
        int corner=i/(SEGMENTS+1);
        return view.y()+(corner==0||corner==3?radius:view.height()-radius)+NY[i]*Math.max(0,radius-inset);
    }

    @FunctionalInterface interface Quad {
        void emit(float ax,float ay,int ai,float bx,float by,int bi,float cx,float cy,int ci,float dx,float dy,int di);
    }
    /** Two concentric rounded rings with transparent edges, not rectangular outlines. */
    static void visit(RealtySpeedLayout.Card view,boolean selected,float hover,int accent,Quad sink){
        if(view.width()<=10||view.height()<=10)return;
        float strength=Math.max(selected?.36f:0f,Math.max(0,Math.min(1,hover)));
        if(strength<=.02f)return;
        int rgb=accent&0xffffff, glow=rgb|(Math.round(52*strength)<<24);
        float radius=radius(view.width(),view.height());
        // Stay inside the actual rounded one-pixel panel border; fade to transparent on both
        // sides, so neither the rounded edge nor the animated model receives a hard stripe.
        float outer=1.05f,peak=1.65f,inner=Math.min(3.35f,radius-.1f);
        ring(view,radius,outer,peak,rgb,glow,sink);
        ring(view,radius,peak,inner,glow,rgb,sink);
    }
    private static void ring(RealtySpeedLayout.Card v,float r,float a,float b,int ca,int cb,Quad sink){
        for(int i=0;i<POINTS;i++){
            int j=(i+1)%POINTS;
            sink.emit(x(v,r,a,i),y(v,r,a,i),ca,
                    x(v,r,a,j),y(v,r,a,j),ca,
                    x(v,r,b,j),y(v,r,b,j),cb,
                    x(v,r,b,i),y(v,r,b,i),cb);
        }
    }
    static void draw(GuiGraphics g,RealtySpeedLayout.Card view,boolean selected,float hover,int accent){
        if(view.width()<=10||view.height()<=10||!selected&&hover<=.02f)return;
        var buffer=g.bufferSource().getBuffer(RenderType.gui());
        var pose=g.pose().last().pose();
        visit(view,selected,hover,accent,(ax,ay,ai,bx,by,bi,cx,cy,ci,dx,dy,di)->{
            buffer.vertex(pose,ax,ay,0).color(ai>>16&255,ai>>8&255,ai&255,ai>>>24).endVertex();
            buffer.vertex(pose,bx,by,0).color(bi>>16&255,bi>>8&255,bi&255,bi>>>24).endVertex();
            buffer.vertex(pose,cx,cy,0).color(ci>>16&255,ci>>8&255,ci&255,ci>>>24).endVertex();
            buffer.vertex(pose,dx,dy,0).color(di>>16&255,di>>8&255,di&255,di>>>24).endVertex();
        });
        g.flush();
    }
    private RealtySpeedGlow(){}
}
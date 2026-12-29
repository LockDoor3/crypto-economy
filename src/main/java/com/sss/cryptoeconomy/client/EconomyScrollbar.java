package com.sss.cryptoeconomy.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Catalogue rail skin; the owning list keeps its viewport, scrolling and drag semantics. */
public final class EconomyScrollbar {
    public static final int WIDTH=7;
    private EconomyScrollbar() {}

    public static void draw(GuiGraphicsExtractor g, EconomyStyle.Palette p, int x, int y, int width, int height,
                            int thumbY, int thumbHeight, boolean active) {
        if(width<=0 || height<=0)return;
        EconomyStyle.panel(g,x,y,width,height,p.inset(),p.border());
        int h=Math.min(height,Math.max(0,thumbHeight));
        if(h==0)return;
        int inset=width>2?1:0;
        EconomyStyle.panel(g,x+inset,clampTop(y,height,thumbY,h),width-2*inset,h,
                active?p.accent():p.muted(),0);
    }
    static int clampTop(int y,int height,int thumbY,int h){
        return Math.max(y,Math.min(y+height-h,thumbY));
    }
    /** Count only the rows intersecting a clipped viewport, including the entering row. */
    public static int visibleRows(int total,int first,int shift,int step,int height){
        if(total<=first||height<=0||step<=0)return 0;
        return Math.max(0,Math.min(total-first,(height+shift+step-1)/step));
    }
    /** Convert a displayed pixel to a row, excluding clipped pixels and row gutters. */
    public static int rowAt(int localY,int shift,int step,int rowHeight,int viewHeight){
        if(localY<0||localY>=viewHeight||step<=0)return -1;
        int pixel=localY+shift;
        return pixel%step<rowHeight?pixel/step:-1;
    }
}

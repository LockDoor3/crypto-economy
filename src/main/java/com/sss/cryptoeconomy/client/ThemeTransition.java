package com.sss.cryptoeconomy.client;

/** Precomputed 300ms palette and selection transition. Rendering samples immutable frames;
 * no allocation in activeFrame(), and retargeting starts from the color already on screen. */
public final class ThemeTransition {
    static final long DURATION=300;
    private static final int STEPS=60;
    public record Frame(EconomyStyle.ThemePaint paint,float blue,float gray,float purple,float green,float netherite){
        public float selection(int index){return switch(index){
            case 0->blue;case 1->gray;case 2->purple;case 3->green;case 4->netherite;
            default->0;
        };}
    }
    private Frame stable,displayed;
    private Frame[] frames;
    private long started;

    public ThemeTransition(EconomyStyle.ThemePaint paint,int selection){reset(paint,selection);}
    private static Frame selected(EconomyStyle.ThemePaint paint,int selection){
        return new Frame(paint,selection==0?1:0,selection==1?1:0,selection==2?1:0,selection==3?1:0,selection==4?1:0);
    }
    public void reset(EconomyStyle.ThemePaint paint,int selection){
        stable=selected(paint,selection);displayed=stable;frames=null;
    }
    /** Only install the temporary paint scope while animating. At rest the original economy
     * painters (including theme-specific branches) draw the exact configured palette. */
    public Frame activeFrame(long now){
        if(frames==null)return null;
        long elapsed=Math.max(0,now-started);
        if(elapsed>=DURATION){frames=null;displayed=stable;return null;}
        return displayed=frames[(int)(elapsed*STEPS/DURATION)];
    }
    public void retarget(EconomyStyle.ThemePaint paint,int selected,long now){
        // Use the actually painted previous frame, even when a click arrives between frames.
        Frame previous=displayed;
        stable=selected(paint,selected);
        frames=new Frame[STEPS];
        frames[0]=previous;
        for(int i=1;i<STEPS;i++){
            float u=i/(float)STEPS,t=u*u*(3-2*u);
            frames[i]=mix(previous,stable,t);
        }
        started=now;
    }
    private static Frame mix(Frame a,Frame b,float t){
        return new Frame(blend(a.paint(),b.paint(),t),lerp(a.blue(),b.blue(),t),lerp(a.gray(),b.gray(),t),
                lerp(a.purple(),b.purple(),t),lerp(a.green(),b.green(),t),lerp(a.netherite(),b.netherite(),t));
    }
    private static EconomyStyle.ThemePaint blend(EconomyStyle.ThemePaint a,EconomyStyle.ThemePaint b,float t){
        var p=a.palette();var q=b.palette();
        var palette=new EconomyStyle.Palette(t<.5f?p.light():q.light(),color(p.window(),q.window(),t),color(p.panel(),q.panel(),t),
                color(p.inset(),q.inset(),t),color(p.button(),q.button(),t),color(p.hover(),q.hover(),t),
                color(p.pressed(),q.pressed(),t),color(p.selected(),q.selected(),t),color(p.disabled(),q.disabled(),t),
                color(p.text(),q.text(),t),color(p.muted(),q.muted(),t),color(p.border(),q.border(),t),
                color(p.accent(),q.accent(),t),color(p.positive(),q.positive(),t),color(p.negative(),q.negative(),t),
                color(p.shadow(),q.shadow(),t));
        return new EconomyStyle.ThemePaint(palette,color(a.selectedDepth(),b.selectedDepth(),t),
                color(a.selectedText(),b.selectedText(),t),color(a.panelDepth(),b.panelDepth(),t));
    }
    private static int color(int a,int b,float t){
        int c=0;
        for(int shift=0;shift<32;shift+=8)c|=Math.round(lerp(a>>>shift&255,b>>>shift&255,t))<<shift;
        return c;
    }
    private static float lerp(float a,float b,float t){return a+(b-a)*t;}
}

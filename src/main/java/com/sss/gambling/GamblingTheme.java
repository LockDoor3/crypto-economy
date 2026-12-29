package com.sss.gambling;

import com.sss.cryptoeconomy.client.EconomyStyle;
import java.math.BigInteger;
import net.minecraft.util.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

public final class GamblingTheme {
    /** Cosmetic client-only form of the existing big-win particles and soft glow. */
    public static final class AuthorCelebration {
        private final AuthorGlowLayers layers=new AuthorGlowLayers();
        private final BigWinParticles[] particles=new BigWinParticles[AuthorGlowLayers.LIMIT];
        private final int[] colors=new int[AuthorGlowLayers.LIMIT];
        private int colorIndex=-1;

        public void start(long now){
            int slot=layers.add(now);
            if(slot<0)return;
            colors[slot]=colorIndex=(colorIndex+1)%4;
            if(particles[slot]==null)particles[slot]=new BigWinParticles();
            particles[slot].start(now,3);
        }

        public void clear(){
            layers.clear();
            for(var burst:particles)if(burst!=null)burst.clear();
        }

        public boolean hasGlow(long now){return layers.count(now)>0;}

        public record CreditGlow(int color,int highlight,int halo,int radius){}

        public CreditGlow creditGlow(long now,float position){
            boolean reduced=reducedGlow();
            float energy=layers.energy(now), peak=0;
            int color=0xffffff;
            for(int i=0;i<particles.length;i++){
                long age=layers.age(i,now);
                if(age<0)continue;
                float center=-.44f+1.88f*(age%850)/850f;
                float spread=(reduced?.31f:.34f)+(reduced?0:.045f)*energy;
                float wave=(float)ease(1-Math.abs(center-position)/spread)*AuthorGlowLayers.fade(age);
                if(wave>peak){peak=wave;color=hue(i,age);}
            }
            if(reduced)return new CreditGlow(color,Math.round(115*peak),Math.round(18*peak),1);
            float extra=Math.max(0,energy-1);
            int spread=1+Math.min(3,Math.round(extra*.75f));
            return new CreditGlow(mix(color,0xffffffff,Math.min(.33f,extra*.08f)),
                    Math.round((169+18*extra)*peak),Math.round((43+13*extra)*peak),spread);
        }

        public void draw(GuiGraphicsExtractor g,long now,int x,int y,int w,int h,int screenW,int screenH){
            float energy=layers.energy(now);
            if(energy<=0)return;
            boolean reduced=reducedGlow();
            int newest=layers.newest(now);
            if(newest<0)return;
            long age=layers.age(newest,now);
            float extra=Math.max(0,energy-1);
            int color=mix(hue(newest,age),0xffffffff,Math.min(.26f,extra*.065f));
            GamblingShapes.softGlow(g,x,y,w,h,GamblingShapes.WINDOW,color,reduced?3:12+extra*3,reduced?1:5,
                    reduced?.35f*Math.min(energy,1):(1.55f+.52f*extra)*Math.min(energy,1));
            for(int i=0;i<particles.length;i++){
                if(layers.age(i,now)>=0&&particles[i]!=null)
                    particles[i].draw(g,now,x,y,w,h,screenW,screenH,1);
            }
        }

        private int hue(int slot,long age){
            double phase=age/750.0;
            int first=(colors[slot]+(int)phase)%4;
            return mix(PlinkoView.tone(first,PlinkoRules.MIN_ROWS,0),
                    PlinkoView.tone((first+1)%4,PlinkoRules.MIN_ROWS,0),(float)ease(phase-Math.floor(phase)));
        }
    }

    /** Same standard frame dimensions for related laptop screens. */
    public static int standardWindowWidth(int viewport){return Math.min(600,Math.max(1,viewport-12));}
    public static int standardWindowHeight(int viewport){return Math.min(340,Math.max(1,viewport-12));}

    static final int GAP = 8, TRANSITION = 250;
    private static final int WINDOW_SHADOW = 0xff080911, WINDOW_SHADOW_OPACITY = 58;
    private static final float WINDOW_SHADOW_X = .75f, WINDOW_SHADOW_Y = 1.5f, WINDOW_SHADOW_FALLOFF = 3.5f;
    public static final int MINES_SLIDER_HEIGHT=18;
    private static final int MINES_SLIDER_INSET=8;

    static GamblingPalette palette() {
        var selected=GamblingConfig.GUI_THEME.get();
        return selected==GamblingPalette.NETHERITE&&!com.sss.cryptoeconomy.AchievementClientState.hasNetherite(com.sss.cryptoeconomy.achievement.AchievementRules.Category.GENERAL)?GamblingPalette.GRAY:selected;
    }
    public static void enforceNetheriteAccess(boolean allowed){
        if(!allowed&&com.sss.cryptoeconomy.UnifiedConfig.clientSpec()!=null&&com.sss.cryptoeconomy.UnifiedConfig.clientSpec().isLoaded()&&GamblingConfig.GUI_THEME.get()==GamblingPalette.NETHERITE){GamblingConfig.GUI_THEME.set(GamblingPalette.GRAY);GamblingConfig.saveClient();}
    }

    public static double ease(double progress) {
        return 1 - Math.pow(1 - Math.max(0, Math.min(1, progress)), 3);
    }

    static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if(com.sss.cryptoeconomy.client.UiEditBridge.observing())com.sss.cryptoeconomy.client.UiEditBridge.paintBox(g,"panel",x,y,w,h,()->drawLayoutPanel(g,x,y,w,h,color));else drawLayoutPanel(g,x,y,w,h,color);


    }

    static void insetPanel(GuiGraphicsExtractor g, int x, int y, int w, int h, int color) {
        if(com.sss.cryptoeconomy.client.UiEditBridge.observing())com.sss.cryptoeconomy.client.UiEditBridge.paintBox(g,"panel",x,y,w,h,()->drawLayoutInsetPanel(g,x,y,w,h,color));else drawLayoutInsetPanel(g,x,y,w,h,color);








    }

    public static int mix(int from, int to, float t) {
        return GamblingPalette.mix(from, to, t);
    }

    static void drawText(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, text, x, y, color, true);
    }

    static void drawText(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color) {
        drawText(g, font, text.getVisualOrderText(), x, y, color);
    }

    static void drawText(GuiGraphicsExtractor g, Font font, FormattedCharSequence text, int x, int y, int color) {
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, text, x, y, color, true);
    }

    static void drawCentered(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color) {
        com.sss.cryptoeconomy.client.UiEditBridge.drawCenteredString(g,font,text,x,y,color);
    }

    static void drawCentered(GuiGraphicsExtractor g, Font font, Component text, int x, int y, int color) {
        com.sss.cryptoeconomy.client.UiEditBridge.drawCenteredString(g,font,text,x,y,color);
    }


    private static final EconomyStyle.Palette[] ECONOMY_PALETTES =
            java.util.Arrays.stream(GamblingPalette.values()).map(GamblingTheme::sharedPalette)
                    .toArray(EconomyStyle.Palette[]::new);

    private static EconomyStyle.Palette sharedPalette(GamblingPalette p) {
        return new EconomyStyle.Palette(p.flat(), p.background, p.panel, p.inset(), p.raised(),
                p.buttonHover(), p.raisedDepth(), p.selectionSurface(), p.disabled(), p.text, p.secondaryText(),
                p.border, p.accent, p.winText(), p.loss(), p.shadow());
    }

    private static final EconomyStyle.ThemePaint[] ECONOMY_THEME_PAINTS=
            java.util.Arrays.stream(GamblingPalette.values()).map(p->new EconomyStyle.ThemePaint(
                    ECONOMY_PALETTES[p.ordinal()],p.selectedDepth(),p.primaryText(),p.navDepth()))
                    .toArray(EconomyStyle.ThemePaint[]::new);

    public static EconomyStyle.ThemePaint economyThemePaint(String name){
        return ECONOMY_THEME_PAINTS[GamblingPalette.valueOf(name).ordinal()];
    }

    public static EconomyStyle.Palette economyPalette(String name) {
        var p = name == null ? palette() : GamblingPalette.valueOf(name);
        return ECONOMY_PALETTES[p.ordinal()];
    }

    public static boolean reducedGlow() { return GamblingConfig.CASES_QUALITY.get() == GamblingConfig.CasesQuality.LOW; }

    public static String economyThemeKey() { return palette().name(); }

    public static void setEconomyTheme(String name) {
        var available = GamblingPalette.valueOf(name);
        if(available==GamblingPalette.NETHERITE&&!com.sss.cryptoeconomy.AchievementClientState.hasNetherite(com.sss.cryptoeconomy.achievement.AchievementRules.Category.GENERAL))return;
        if (palette() == available) return;
        GamblingConfig.GUI_THEME.set(available);
        GamblingConfig.saveClient();
    }

    public static void economyWindow(GuiGraphicsExtractor g, int x, int y, int w, int h, float opacity) {
        if(com.sss.cryptoeconomy.client.UiEditBridge.observing())com.sss.cryptoeconomy.client.UiEditBridge.paintBox(g,"window",x,y,w,h,()->drawLayoutEconomyWindow(g,x,y,w,h,opacity));else drawLayoutEconomyWindow(g,x,y,w,h,opacity);














    }

    public static void economyBolt(GuiGraphicsExtractor g, int x, int y, int color, int surface, boolean active) {
        GamblingButton.drawBolt(g, x, y, 1, color, surface, active);
    }

    /** Explicit-radius antialiased cell; preserves the caller's exact color and opacity. */
    public static void economyRoundedCell(GuiGraphicsExtractor g,float x,float y,float w,float h,float radius,int color){
        GamblingShapes.cell(g,x,y,w,h,radius,color);
    }

    public static void economyRoundedBar(GuiGraphicsExtractor g, float x, float y, float w, float h, int color) {
        if(com.sss.cryptoeconomy.client.UiEditBridge.observing())com.sss.cryptoeconomy.client.UiEditBridge.paintBox(g,"bar",Math.round(x),Math.round(y),Math.round(w),Math.round(h),()->drawLayoutEconomyRoundedBar(g,x,y,w,h,color));else drawLayoutEconomyRoundedBar(g,x,y,w,h,color);


    }

    /** Same glow and marker geometry as the Gambling sidebar. */
    public static void economyNavigationMarker(GuiGraphicsExtractor g, int x, float y, int height) {
        GamblingShapes.rect(g, x - 1, y + 2, 5, height - 7, 2.5f, palette().navGlow());
        GamblingShapes.rect(g, x, y + 3, 2, height - 9, 1, palette().navMarker());
    }

    public static void economyNoticePanel(GuiGraphicsExtractor g,int x,int y,int w,int h){
        if(com.sss.cryptoeconomy.client.UiEditBridge.observing())com.sss.cryptoeconomy.client.UiEditBridge.paintBox(g,"panel",x,y,w,h,()->drawLayoutEconomyNoticePanel(g,x,y,w,h));else drawLayoutEconomyNoticePanel(g,x,y,w,h);



    }

    public static void economyPanel(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int edge) {
        if(com.sss.cryptoeconomy.client.UiEditBridge.observing())com.sss.cryptoeconomy.client.UiEditBridge.paintBox(g,"panel",x,y,w,h,()->drawLayoutEconomyPanel(g,x,y,w,h,fill,edge));else drawLayoutEconomyPanel(g,x,y,w,h,fill,edge);





    }

    public static float economyButtonOffset(int w,int h,boolean enabled,float depression) {
        if(!enabled)return 0;
        int depth=EconomyStyle.buttonDepth(w,h);
        return EconomyStyle.theme().light()?Math.round(depression*depth):depression*Math.max(0,depth-.5f);
    }

    /** Identical vector X for every laptop close control, using the face's actual vertical travel. */
    public static void closeGlyph(GuiGraphicsExtractor g,int x,int y,int w,int h,float depth,float faceOffset,int ink) {
        var glyph=com.sss.cryptoeconomy.client.CloseGlyphGeometry.at(x,y,w,h,depth,faceOffset);
        if(!glyph.visible())return;
        int clear=GamblingMesh.alpha(ink,0);
        GamblingMesh.draw(g,mesh->{
            var center=new GamblingMesh.Point(glyph.centerX(),glyph.centerY());
            for(int i=0;i<12;i++) {
                int j=(i+1)%12;
                var a=glyph.vertex(i,false);var b=glyph.vertex(j,false);
                var c=glyph.vertex(j,true);var d=glyph.vertex(i,true);
                var ai=new GamblingMesh.Point(a.x(),a.y());var bi=new GamblingMesh.Point(b.x(),b.y());
                mesh.triangle(center,ai,bi,ink);
                mesh.quad(ai,ink,bi,ink,new GamblingMesh.Point(c.x(),c.y()),clear,
                        new GamblingMesh.Point(d.x(),d.y()),clear);
            }
        });
    }

    public static int economyButton(GuiGraphicsExtractor g, int x, int y, int w, int h,
                                    boolean enabled, boolean selected, float hover,
                                    float depression, int accentOverride) {
        return economyButton(g,x,y,w,h,enabled,selected,hover,depression,accentOverride,false);
    }

    /** Category navigation shares the blue sidebar's contrasting shadow, not the general button's. */
    public static int economySidebarButton(GuiGraphicsExtractor g,int x,int y,int w,int h,boolean selected,
                                           float hover,float depression) {
        return economyPanelButton(g,x,y,w,h,true,selected,hover,depression,0);
    }

    /** Active neutral controls on the blue panel use the sidebar's visible depth. */
    public static int economyPanelButton(GuiGraphicsExtractor g,int x,int y,int w,int h,boolean enabled,boolean selected,
                                         float hover,float depression,int accentOverride) {
        return economyButton(g,x,y,w,h,enabled,selected,hover,depression,accentOverride,true);
    }

    private static int economyButton(GuiGraphicsExtractor g,int x,int y,int w,int h,boolean enabled,boolean selected,
                                     float hover,float depression,int accentOverride,boolean onPanel) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"button",x,y,w,h)) {
        var transition=EconomyStyle.settingsFrame();
        if(transition!=null)return transitioningEconomyButton(g,x,y,w,h,enabled,selected?1f:0f,
                hover,depression,accentOverride,onPanel,transition.paint());
        var p = palette();
        if (w <= 0 || h <= 0) return p.text;
        selected &= enabled;
        int depth = EconomyStyle.buttonDepth(w, h);
        int emphasis = accentOverride == 0 ? p.accent : accentOverride;
        if (p.flat()) {
            int face = !enabled ? p.disabled() : selected ? p.active : p.raised();
            if (enabled && accentOverride != 0) face = mix(face, emphasis, selected ? .29f : .08f);
            if (enabled) face = mix(face, selected ? p.primaryHover() : p.buttonHover(), hover * .6f);
            int edge = selected ? p.selectedDepth() : p.border;
            if (enabled && !selected) edge = mix(edge, emphasis, hover * .65f);
            int shadow = selected ? p.selectedDepth() : p.raisedDepth();
            if (depth > 0) GamblingShapes.rect(g, x, y + depth, w, h - depth, 5, shadow);
            int dy = (int)economyButtonOffset(w,h,enabled,depression);
            if (w < 3 || h - depth < 3) GamblingShapes.rect(g, x, y + dy, w, h - depth, 5, face);
            else GamblingShapes.outline(g, x, y + dy, w, h - depth, 5, edge, face);
            return !enabled ? p.secondaryText() : selected ? p.primaryText() : p.text;
        }
        int face = !enabled ? p.disabled() : selected ? p.active : p.raised();
        if (enabled && accentOverride != 0) face = mix(face, emphasis, selected ? .29f : .08f);
        if (enabled) face = mix(face, p.flat() && selected ? p.primaryHover() : p.buttonHover(), hover * .15f);
        int shadow = selected ? p.selectedDepth()
                : onPanel && enabled && p == GamblingPalette.BLUE ? p.navDepth() : p.raisedDepth();
        int gleam = mix(face, emphasis, enabled ? .06f + (selected ? .06f : 0) : .03f);
        GamblingShapes.raised(g, x, y, w, h, 5, depth,
                economyButtonOffset(w,h,enabled,depression), shadow, face, gleam);
        return !enabled ? p.secondaryText() : selected ? p.primaryText() : p.text;
    
        }}

    /** Same raised geometry as the ordinary theme card, with selection and palette eased
     * only inside the laptop settings render scope. Swatch colors themselves remain static. */
    public static int economyThemeCardButton(GuiGraphicsExtractor g,int x,int y,int w,int h,boolean enabled,
                    EconomyStyle.Theme theme,float hover,float depression){
        var transition=EconomyStyle.settingsFrame();
        if(transition==null)return economyPanelButton(g,x,y,w,h,enabled,
                theme==EconomyStyle.currentTheme(),hover,depression,0);
        try(var layoutPreview=com.sss.cryptoeconomy.client.UiEditBridge.box(g,"button",x,y,w,h)){
            return transitioningEconomyButton(g,x,y,w,h,enabled,transition.selection(theme.ordinal()),
                    hover,depression,0,true,transition.paint());
        }
    }

    private static int transitioningEconomyButton(GuiGraphicsExtractor g,int x,int y,int w,int h,boolean enabled,
                    float selected,float hover,float depression,int accentOverride,boolean onPanel,EconomyStyle.ThemePaint paint){
        var p=paint.palette();
        if(w<=0||h<=0)return p.text();
        if(!enabled)selected=0;
        int depth=EconomyStyle.buttonDepth(w,h);
        int emphasis=accentOverride==0?p.accent():accentOverride;
        int face=!enabled?p.disabled():mix(p.button(),p.selected(),selected);
        if(enabled&&accentOverride!=0)face=mix(face,emphasis,.08f+.21f*selected);
        if(enabled)face=mix(face,p.hover(),hover*.15f);
        int shadow=mix(onPanel&&enabled?paint.panelDepth():p.pressed(),paint.selectedDepth(),selected);
        int gleam=mix(face,emphasis,enabled?.06f+.06f*selected:.03f);
        GamblingShapes.raised(g,x,y,w,h,5,depth,economyButtonOffset(w,h,enabled,depression),shadow,face,gleam);
        return !enabled?p.muted():mix(p.text(),paint.selectedText(),selected);
    }

    public static double minesSliderFraction(double cursorX,int x,int width){
        return Math.max(0,Math.min(1,(cursorX-x-MINES_SLIDER_INSET)/Math.max(1,width-2*MINES_SLIDER_INSET)));
    }

    /** The compact Mines slider painter, also reused by the laptop shop without changing its hitbox. */
    public static void drawMinesSlider(GuiGraphicsExtractor g,Font font,int x,int y,int width,int height,
                                       Component caption,double value,boolean active){
        var p=palette();
        if (p.flat() && width >= 3 && height >= 3) {
            float radius = Math.min(width, height) >= 30 ? GamblingShapes.PANEL : GamblingShapes.BUTTON;
            GamblingShapes.outline(g, x, y, width, height, radius, p.border, p.card);
        } else {
            panel(g,x,y,width,height,p.card);
        }
        int trackX=x+MINES_SLIDER_INSET,trackY=y+height-6,trackWidth=width-2*MINES_SLIDER_INSET;
        int end=trackX+(int)Math.round(trackWidth*Math.max(0,Math.min(1,value)));
        g.fill(trackX,trackY,trackX+trackWidth,trackY+2,p.flat() ? p.chartGrid() : p.background);
        g.fill(trackX,trackY,end,trackY+2,p.motionFill());
        panel(g,end-3,trackY-2,7,6,active?p.accent:p.secondaryText());
        if(font.width(caption)<=width-4)drawCentered(g,font,caption,x+width/2,y+2,p.text);
        else GamblingCards.text(g,font,caption,x+width/2,y+2,width-4,1,p.text);
    }

    static BigInteger interpolateBalance(BigInteger from,BigInteger to,long at,long now){
        if(now-at>=TRANSITION||from.equals(to))return to;
        long numerator=(long)(ease((now-at)/(double)TRANSITION)*1000);
        return from.add(to.subtract(from).multiply(BigInteger.valueOf(numerator)).divide(BigInteger.valueOf(1000)));
    }

    public static final int AMOUNT_FRAME_HEIGHT=BalanceDisplay.HEIGHT;
    public static final int AMOUNT_FRAME_PADDING=BalanceDisplay.PAD;

    /** Same backing as the numeric portion of the header balance. */
    public static void economyAmountFrame(GuiGraphicsExtractor g,int x,int y,int width){
        var p=palette();
        GamblingShapes.outline(g,x,y,width,AMOUNT_FRAME_HEIGHT,GamblingShapes.INPUT,p.border,p.balanceSurface());
    }

    /** Standard Gambling balance chip, also used by other laptop apps. */
    public static final class UsdtBadge {
        public record Bounds(int x, int y, int w, int h) {}
        private final BalanceDisplay display = new BalanceDisplay();
        private final boolean shopGambling;
        public UsdtBadge(){ this(false); }
        private UsdtBadge(boolean shopGambling){ this.shopGambling=shopGambling; }

        /** Explicit opt-in; Realty and named Wallet badges keep their own existing threshold. */
        public static UsdtBadge shopGambling(){ return new UsdtBadge(true); }
        private final com.sss.cryptoeconomy.client.BalanceMotion namedMotion =
                new com.sss.cryptoeconomy.client.BalanceMotion();
        private BigInteger from,to;
        private long changed;

        public Bounds render(GuiGraphicsExtractor g,Font font,BigInteger cents,int right,int top,int totalWidth){
            return render(g,font,cents,cents,right,top,totalWidth,Util.getMillis());
        }

        /** Standard USDT presentation, shared by every laptop app. */
        public Bounds renderNamed(GuiGraphicsExtractor g, Font font, java.math.BigDecimal amount, String languageTag,
                                  int right, int top, int totalWidth) {
            return renderNamed(g,font,amount,languageTag,right,top,totalWidth,null);
        }

        public Bounds renderNamed(GuiGraphicsExtractor g,Font font,java.math.BigDecimal amount,String languageTag,
                                  int right,int top,int totalWidth,String narrowLabel) {
            int budget = Math.max(0, totalWidth - font.width("USDT") - BalanceDisplay.LABEL_GAP);
            long now = Util.getMillis();
            namedMotion.accept(amount, now);
            var badge = display.namedFrame(amount, namedMotion.amountAt(now), languageTag, font::width,
                    right, budget, now, narrowLabel);
            if (right - badge.left() < BalanceDisplay.PAD * 2) return null;
            return paintBalance(g, font, badge.number(), badge.left(), top, right,
                    badge.scaleToFit(font.width(badge.number())));
        }

        public String exactAmount(){return display.exact();}

        public Bounds renderAnimated(GuiGraphicsExtractor g,Font font,BigInteger cents,int right,int top,int totalWidth){
            long now=Util.getMillis();
            if(to==null){
                from=to=cents;
                changed=now;
            }else if(!to.equals(cents)){
                from=sample(now);
                to=cents;
                changed=now;
            }
            return render(g,font,cents,sample(now),right,top,totalWidth,now);
        }

        private BigInteger sample(long now){
            if(from.bitLength()>256||to.bitLength()>256)return to;
            return interpolateBalance(from,to,changed,now);
        }

        private Bounds render(GuiGraphicsExtractor g,Font font,BigInteger actual,BigInteger animated,
                              int right,int top,int totalWidth,long now){
            int budget=Math.max(0,totalWidth-font.width("USDT")-BalanceDisplay.LABEL_GAP);
                String languageTag=net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected();
            var badge=shopGambling?display.shopGamblingFrame(actual,animated,languageTag,font::width,right,budget,now):
                    display.frame(actual,animated,languageTag,font::width,right,budget,now);
            if(right-badge.left()<BalanceDisplay.PAD*2)return null;
            return paintBalance(g,font,badge.number(),badge.left(),top,right);
        }
    }

    static UsdtBadge.Bounds paintBalance(GuiGraphicsExtractor g, Font font, String number, float left, int top, int right) {
        return paintBalance(g, font, number, left, top, right,
                Math.max(0F, Math.min(1F,(right-left-BalanceDisplay.PAD*2)/Math.max(1,font.width(number)))));
    }

    private static UsdtBadge.Bounds paintBalance(GuiGraphicsExtractor g, Font font, String number, float left, int top,
                                                int right, float scale) {
        var p = palette();
        int baseline = top + 5, labelWidth = font.width("USDT");
        int labelX = Math.round(left) - BalanceDisplay.LABEL_GAP - labelWidth;
        boolean reducedGlow = GamblingConfig.CASES_QUALITY.get() == GamblingConfig.CasesQuality.LOW;
        GamblingPlots.balanceHalo(g, labelX + labelWidth / 2.0, baseline + (font.lineHeight - 1) / 2.0,
                labelWidth, p.accent, p.balanceGlowOpacity(reducedGlow), reducedGlow);
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, "USDT", labelX, baseline, p.balanceLabel(), false);
        GamblingShapes.outline(g, left, top, right - left, BalanceDisplay.HEIGHT,
                GamblingShapes.INPUT, p.border, p.balanceSurface());
        int digits = font.width(number);
        if (scale >= 1F) {
            drawText(g, font, number, Math.round((left + right - digits) / 2), baseline, p.balanceDigits());
        } else if (scale > 0F) {
            g.pose().pushMatrix();
            g.pose().translate((float)((left + right - digits * scale) / 2F),(float)(baseline + (1F - scale) * 4F));
            g.pose().scale((float)(scale),(float)(scale));
            drawText(g, font, number, 0, 0, p.balanceDigits());
            g.pose().popMatrix();
        }
        return new UsdtBadge.Bounds(labelX, top, right - labelX, BalanceDisplay.HEIGHT);
    }

    /** The native Gambling statistics card treatment, without any game data or hitbox. */
    public static void portfolioStatCard(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h,
                                         Component caption, String icon, String value, String unit, int ink) {
        if (w < 20 || h < 28) return;
        var p = palette();
        insetPanel(g, x, y, w, h, p.background);
        boolean roomy = h >= 40;
        int labelY = y + (roomy ? 5 : 3);
        drawText(g, font, icon, x + 6, labelY, ink);
        String label = caption.getString();
        int measured = Math.max(1, font.width(label));
        int available = Math.max(1, w - 22);
        if (measured <= available) drawText(g, font, label, x + 17, labelY, p.secondaryText());
        else {
            float scale = (float) available / measured;
            g.pose().pushMatrix();
            try {
                g.pose().translate((float)(x + 17),(float)(labelY));
                g.pose().scale((float)(scale),(float)(scale));
                drawText(g, font, label, 0, 0, p.secondaryText());
            } finally { g.pose().popMatrix(); }
        }
        int center = x + w / 2;
        GamblingCards.text(g, font, Component.literal(value), center, y + (roomy ? 19 : 12),
                w - 12, roomy ? 1.5f : 1.05f, ink);
        if (!unit.isEmpty()) GamblingCards.text(g, font, Component.literal(unit), center, y + (roomy ? 34 : 22),
                w - 12, roomy ? .60f : .53f, p.secondaryText());
    }

    private GamblingTheme() {}

    private static void drawLayoutPanel(GuiGraphicsExtractor g,int x,int y,int w,int h,int color) {
        GamblingShapes.rect(g, x, y, w, h, Math.min(w, h) >= 30 ? GamblingShapes.PANEL : GamblingShapes.BUTTON, color);
    
            }

    private static void drawLayoutInsetPanel(GuiGraphicsExtractor g,int x,int y,int w,int h,int color) {
        var theme = palette();
        if (theme.flat()) {
            float radius = Math.min(w, h) >= 30 ? GamblingShapes.PANEL : GamblingShapes.BUTTON;
            GamblingShapes.outline(g, x, y, w, h, radius, theme.border, theme.inset());
        } else {
            panel(g, x, y, w, h, color);
        }
    
            }

    private static void drawLayoutEconomyWindow(GuiGraphicsExtractor g,int x,int y,int w,int h,float opacity) {
        if (w <= 0 || h <= 0 || opacity <= 0) return;
        float windowAlpha = Math.min(1, opacity);
        float radius = Math.min(GamblingShapes.WINDOW, Math.min(w, h) / 2f);
        int shadowAlpha = Math.round(WINDOW_SHADOW_OPACITY * windowAlpha);
        if (shadowAlpha > 0) {
            float sx = x + WINDOW_SHADOW_X, sy = y + WINDOW_SHADOW_Y;
            // Deliberately palette-independent. The filled contact shadow feathers into the outer falloff.
            GamblingShapes.rect(g, sx, sy, w, h, radius, GamblingMesh.alpha(WINDOW_SHADOW, shadowAlpha));
            GamblingShapes.softGlow(g, sx, sy, w, h, radius, WINDOW_SHADOW,
                    WINDOW_SHADOW_FALLOFF, 5, shadowAlpha / 37f);
        }
        GamblingShapes.rect(g, x, y, w, h, radius,
                GamblingMesh.alpha(EconomyStyle.theme().window(), Math.round(255 * windowAlpha)));
    
            }

    private static void drawLayoutEconomyPanel(GuiGraphicsExtractor g,int x,int y,int w,int h,int fill,int edge) {
        if (w <= 0 || h <= 0) return;
        float radius = Math.min(w, h) >= 30 ? GamblingShapes.PANEL : GamblingShapes.BUTTON;
        if ((edge >>> 24) == 0 || w < 3 || h < 3) GamblingShapes.rect(g, x, y, w, h, radius, fill);
        else GamblingShapes.outline(g, x, y, w, h, radius, edge, fill);
    
            }

    private static void drawLayoutEconomyNoticePanel(GuiGraphicsExtractor g,int x,int y,int w,int h) {
        var p=palette();
        GamblingShapes.outline(g,x,y,w,h,5,p.border,p.inset());
    
            }

    private static void drawLayoutEconomyRoundedBar(GuiGraphicsExtractor g,float x,float y,float w,float h,int color) {
        GamblingShapes.rect(g, x, y, w, h, Math.min(w, h) / 2f, color);
    
            }
}



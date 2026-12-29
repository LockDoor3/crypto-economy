package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.cryptoeconomy.client.MenuNavigationPress;
import com.sss.cryptoeconomy.client.ThemeTransition;
import com.sss.gambling.GamblingTheme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;

/** In-menu preferences view: the same global theme choices and swatches as Gambling. */
final class LaptopThemePicker {
    private static final Component HEADING = Component.translatable("crypto_economy.laptop.settings");
    private static final Component THEME_TITLE = Component.translatable("gambling.settings.theme");
    private final EconomyStyle.Theme[] THEMES=java.util.Arrays.stream(EconomyStyle.Theme.values())
        .filter(t->t!=EconomyStyle.Theme.NETHERITE||AchievementClientState.hasNetherite(com.sss.cryptoeconomy.achievement.AchievementRules.Category.GENERAL)).toArray(EconomyStyle.Theme[]::new);
    private static final String CREDIT_PREFIX="by ", AUTHOR="SSS_Loc";
    private static final String CREDIT = CREDIT_PREFIX + AUTHOR + ModList.get().getModContainerById(CryptoEconomy.ID)
            .map(mod -> " \u2022 v" + mod.getModInfo().getVersion()).orElse("");
    static final String OPEN_SETTINGS="laptop.settings",BACK="laptop.theme.back",HUD_POSITION="laptop.theme.position";
    private static final String[] GEAR = {
        "...###...",
        ".#.###.#.",
        ".#######.",
        "###...###",
        "###...###",
        "###...###",
        ".#######.",
        ".#.###.#.",
        "...###..."
    };
    private final List<Button> widgets = new ArrayList<>(THEMES.length + 5);
    private final Font font;
    private final int x, y, width, height, bodyTop, bodyHeight, pad, footerY, frameInset;
    private final AuthorCreditGesture creditGesture=new AuthorCreditGesture();
    private final GamblingTheme.AuthorCelebration celebration=new GamblingTheme.AuthorCelebration();
    private final boolean compact;
    private final ThemeTransition transition=new ThemeTransition(EconomyStyle.paint(EconomyStyle.currentTheme()),
            EconomyStyle.currentTheme().ordinal());
    private boolean shown;
    ThemeTransition.Frame visualFrame(){return transition.activeFrame(net.minecraft.util.Util.getMillis());}

    private void selectTheme(EconomyStyle.Theme theme){
        if(theme==EconomyStyle.Theme.NETHERITE&&!AchievementClientState.hasNetherite(com.sss.cryptoeconomy.achievement.AchievementRules.Category.GENERAL))return;
        if(EconomyStyle.currentTheme()==theme)return;
        long now=net.minecraft.util.Util.getMillis();
        EconomyStyle.setTheme(theme); // the selected config is not delayed by the visual effect
        transition.retarget(EconomyStyle.paint(theme),theme.ordinal(),now);
    }

    LaptopThemePicker(Font font,int x,int y,int width,int height,Runnable back,Runnable keyboardBack,Runnable balancePosition,MenuNavigationPress navigation) {
        this.font = font;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        var layout=LaptopThemeLayout.fit(width,height,font.lineHeight,THEMES.length);
        frameInset=layout.frameInset();pad=layout.cardInset();
        compact=height<165;
        bodyTop=y+layout.frameTop();bodyHeight=layout.frameHeight();footerY=y+layout.footerY();
        int left=x+frameInset,available=layout.frameWidth(),toggleHeight=layout.toggleHeight(),toggleGap=layout.toggleGap();
        widgets.add(closeButton(x+layout.frameRight()-EconomyStyle.HEADER_CLOSE_WIDTH,y+layout.backTop(),
                EconomyStyle.HEADER_CLOSE_WIDTH,layout.backHeight(),back,keyboardBack,value->navigation.closeDepression(BACK,(float)value)));

        for(int i=0;i<THEMES.length;i++){
            int column=i%layout.columns(),row=i/layout.columns();
            widgets.add(themeButton(x+layout.cardX(column),y+layout.cardY(row),layout.cardW(column),layout.cardHeight(),THEMES[i]));
        }
        // Every outer preference row has exactly the same bounds as the frame above.
        widgets.add(EconomyStyle.widget(left,y+layout.toggleY(0),available,toggleHeight,
            pricesLabel(), b -> {
                CryptoEconomy.OUTSIDE_PRICES.set(!CryptoEconomy.OUTSIDE_PRICES.get());
                UnifiedConfig.clientSpec().save();
                b.setMessage(pricesLabel());
            }));
        int balanceY=y+layout.toggleY(1);
        int gearSpace=toggleHeight+toggleGap;
        var balance = EconomyStyle.rowLabelWidget(left,balanceY,layout.balanceWidth(),toggleHeight,gearSpace,
            balanceLabel(),b->{
                CryptoEconomy.SHOW_BALANCE_HUD.set(!CryptoEconomy.SHOW_BALANCE_HUD.get());
                UnifiedConfig.clientSpec().save();
                refreshBalanceButton(b);
            });
        refreshBalanceButton(balance);
        widgets.add(balance);
        widgets.add(gearButton(x+layout.gearX(),balanceY,toggleHeight,
                Component.translatable("crypto_economy.laptop.hud_position_title"),balancePosition,()->navigation.pressed(HUD_POSITION)));
        var style=EconomyStyle.widget(left,y+layout.toggleY(2),available,toggleHeight,
                HudBalanceOverlay.styleName(),b->{
                    HudBalanceOverlay.cycleStyle();
                    refreshStyleButton(b);
                });
        refreshStyleButton(style);
        widgets.add(style);
        show(false, false);
    }

    private void refreshStyleButton(Button button){
        var label=HudBalanceOverlay.styleLabel();
        button.setMessage(font.width(label)<=button.getWidth()-6?label:HudBalanceOverlay.styleName());
        button.setTooltip(Tooltip.create(label));
    }

    private void refreshBalanceButton(Button button) {
        var label = balanceLabel();
        button.setMessage(label);
        button.setTooltip(font.width(label) > button.getWidth() - 6 ? Tooltip.create(label) : null);
    }

    private static Component balanceLabel(){
        return Component.translatable(CryptoEconomy.SHOW_BALANCE_HUD.get()
                ?"crypto_economy.laptop.hud_balance_on":"crypto_economy.laptop.hud_balance_off");
    }

    private static Component pricesLabel() {
        return Component.translatable(CryptoEconomy.OUTSIDE_PRICES.get()
            ? "crypto_economy.laptop.prices_on" : "crypto_economy.laptop.prices_off");
    }

    List<Button> widgets() {
        return widgets;
    }

    Button initialFocus() {
        return widgets.get(EconomyStyle.currentTheme().ordinal() + 1);
    }

    boolean closeHit(double x,double y){return !widgets.isEmpty()&&widgets.get(0).isMouseOver(x,y);}

    void show(boolean visible, boolean interactive) {
        if(visible&&!shown)transition.reset(EconomyStyle.paint(EconomyStyle.currentTheme()),EconomyStyle.currentTheme().ordinal());
        shown=visible;
        if(!visible){creditGesture.reset();celebration.clear();}
        for (Button widget : widgets) {
            widget.visible = visible;
            widget.active = visible && interactive;
        }
    }

    void render(GuiGraphicsExtractor g) {
        var p = EconomyStyle.theme();
        String text = font.plainSubstrByWidth(HEADING.getString(), Math.max(0, width - 2 * pad - EconomyStyle.HEADER_CLOSE_WIDTH - 6));
        com.sss.cryptoeconomy.client.UiEditBridge.drawAlignedString(g,font,text,x+pad,y+10,p.accent(),!p.light(),x+pad,y+10,Math.max(1,width-2*pad-EconomyStyle.HEADER_CLOSE_WIDTH-6),font.lineHeight,0);
        EconomyStyle.panel(g,x+frameInset,bodyTop,width-2*frameInset,bodyHeight,
            p.panel(), p.border());
        String themeTitle = font.plainSubstrByWidth(THEME_TITLE.getString(), Math.max(0, width - 2 * pad));
        com.sss.cryptoeconomy.client.UiEditBridge.drawAlignedString(g,font,themeTitle,x+pad,bodyTop+(compact?2:4),p.text(),!p.light(),x+pad,bodyTop+(compact?2:4),Math.max(1,width-2*pad),font.lineHeight,0);
        renderCredit(g, p);
    }

    private float creditScale(int textWidth){
        return Math.min(1f,(width-2*pad)/(float)Math.max(1,textWidth));
    }

    boolean clickCredit(double mx,double my,int button){
        int right=x+width-pad,textWidth=font.width(CREDIT);
        float scale=creditScale(textWidth);
        if(button!=0||mx<right-textWidth*scale||mx>=right||my<footerY||my>=footerY+font.lineHeight*scale){
            creditGesture.reset();
            return false;
        }
        long now=net.minecraft.util.Util.getMillis();
        if(creditGesture.click(now))celebration.start(now);
        return true;
    }

    void renderCelebration(GuiGraphicsExtractor g){
        celebration.draw(g,net.minecraft.util.Util.getMillis(),x,y,width,height,g.guiWidth(),g.guiHeight());
    }

    private void renderCredit(GuiGraphicsExtractor g, EconomyStyle.Palette p) {
        int textWidth = font.width(CREDIT);
        float scale = creditScale(textWidth);
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)(x + width - pad),(float)(footerY));
            g.pose().scale((float)(scale),(float)(scale));
            long now=net.minecraft.util.Util.getMillis(); try(var layoutCredit=com.sss.cryptoeconomy.client.UiEditBridge.text(g,-textWidth,0,textWidth,font.lineHeight,2)){
            if(celebration.hasGlow(now))drawCreditGlow(g,now,-textWidth+font.width(CREDIT_PREFIX),false);
            g.text(font,CREDIT,-textWidth,0,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(p.muted()),!p.light());
            if(celebration.hasGlow(now))drawCreditGlow(g,now,-textWidth+font.width(CREDIT_PREFIX),true);}
        } finally {
            g.pose().popMatrix();
        }
    }

    private void drawCreditGlow(GuiGraphicsExtractor g,long now,int left,boolean foreground){
        int span=font.width(AUTHOR);
        int px=left;
        for(int i=0;i<AUTHOR.length();i++){
            String glyph=AUTHOR.substring(i,i+1);
            int advance=font.width(glyph);
            var glow=celebration.creditGlow(now,(px-left+advance*.5f)/Math.max(1,span));
            if(foreground){
                if(glow.highlight()>=4)g.text(font,glyph,px,0,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(EconomyStyle.alpha(glow.color(),glow.highlight())),false);
            }else if(glow.halo()>=4){
                int spread=glow.radius();
                for(int d=spread;d>0;d--){
                    int alpha=Math.round(glow.halo()*(spread+1f-d)/(spread+1f));
                    if(alpha<4)continue;
                    int ink=EconomyStyle.alpha(glow.color(),alpha);
                    g.text(font,glyph,px-d,0,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(ink),false);
                    g.text(font,glyph,px+d,0,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(ink),false);
                    g.text(font,glyph,px,-d,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(ink),false);
                    g.text(font,glyph,px,d,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(ink),false);
                }
            }
            px+=advance;
        }
    }

    private Button themeButton(int x, int y, int w, int h, EconomyStyle.Theme theme) {
        return new Button(x, y, w, h, theme.label(), b -> {
            selectTheme(theme);
        }, narration -> narration.get()) {
            private final EconomyStyle.Motion motion = new EconomyStyle.Motion();

            @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput) {
                motion.press();
                super.onPress(ceInput);
            }

            @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float partialTick) { try(var layoutPreview=com.sss.cryptoeconomy.client.UiEditBridge.namedWidget(g,"laptop.theme/"+theme.key(),getX(),getY(),getWidth(),getHeight(),false)){
                motion.update(active && isHoveredOrFocused());
                var live = EconomyStyle.theme();
                var preview = EconomyStyle.palette(theme);
                boolean selected = theme == EconomyStyle.currentTheme();
                int bx = getX(), by = getY();
                int shift = Math.round(motion.depression() * 2);
                int color = GamblingTheme.economyThemeCardButton(g,bx,by,w,h,active,theme,
                    motion.hover(),motion.depression() > .5f ? 1f : 0f);
                if (h < 20) {
                    int face=h-EconomyStyle.buttonDepth(w,h);
                    float scale=Math.min(1f,Math.max(1,face-1)/(float)Math.max(1,font.lineHeight));
                    String compact=font.plainSubstrByWidth(getMessage().getString(),Math.max(1,(int)((w-5)/scale)));
                    if(scale>=1f){
                        int textY=by+Math.max(1,(face-font.lineHeight)/2)+shift;
                        com.sss.cryptoeconomy.client.UiEditBridge.drawAlignedString(g,font,compact,bx+(w-font.width(compact))/2,textY,color,!live.light(),bx+2,textY,Math.max(1,w-4),font.lineHeight,1);
                    }else{
                        // Very short but valid responsive cards scale their actual label inside the face.
                        int slot=Math.max(1,(int)Math.ceil((w-4)/scale));
                        g.pose().pushMatrix();
                        try{
                            g.pose().translate((float)(bx+w/2f),(float)(by+Math.max(0,(face-font.lineHeight*scale)/2)+shift));
                            g.pose().scale((float)(scale),(float)(scale));
                            com.sss.cryptoeconomy.client.UiEditBridge.drawAlignedString(g,font,compact,-font.width(compact)/2,0,color,!live.light(),-slot/2,0,slot,font.lineHeight,1);
                        }finally{g.pose().popMatrix();}
                    }
                    return;
                }
                int band = Math.max(2, Math.min(7, (w - 10) / 3));
                int left = bx + (w - 3 * band) / 2;
                int swatchHeight = h < 26 ? 4 : 6;
                int gap = h < 26 ? 3 : 4;
                int contentHeight = swatchHeight + gap + font.lineHeight;
                int swatchTop = by + Math.max(1, (h - EconomyStyle.buttonDepth(w, h) - contentHeight) / 2) + shift;
                EconomyStyle.panel(g, left - 1, swatchTop - 1, 3 * band + 2, swatchHeight + 2,
                    preview.window(), EconomyStyle.mix(live.muted(),live.accent(),
                        EconomyStyle.settingsFrame()==null?(selected?1f:0f):EconomyStyle.settingsFrame().selection(theme.ordinal())));
                g.fill(left + band, swatchTop, left + band * 2, swatchTop + swatchHeight, preview.panel());
                g.fill(left + band * 2, swatchTop, left + band * 3, swatchTop + swatchHeight, preview.accent());

                String label = getMessage().getString();
                int textWidth = font.width(label);
                float scale = Math.min(1, (w - 6) / (float) Math.max(1, textWidth));
                g.pose().pushMatrix();
                g.pose().translate((float)(bx + w / 2f),(float)(swatchTop + swatchHeight + gap));
                g.pose().scale((float)(scale),(float)(scale));
                com.sss.cryptoeconomy.client.UiEditBridge.drawAlignedString(g,font,label,-textWidth/2,0,color,!live.light(),-(int)Math.ceil((w-6)/scale)/2,0,Math.max(1,(int)Math.ceil((w-6)/scale)),font.lineHeight,1);
                g.pose().popMatrix();
            }}
        };
    }

    private static Button closeButton(int x,int y,int w,int h,Runnable back,Runnable keyboardBack,java.util.function.DoubleUnaryOperator depressionForClose){
        Component label=Component.translatableWithFallback("crypto_economy.mining_payout.back","Back");
        var widget=new Button(x,y,w,h,label,b->back.run(),narration->narration.get()){
            private final EconomyStyle.Motion motion=new EconomyStyle.Motion();
            @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput){
                if(ceInput instanceof net.minecraft.client.input.MouseButtonEvent){motion.press();super.onPress(ceInput);}else keyboardBack.run();
            }
            @Override protected void extractContents(GuiGraphicsExtractor g,int mx,int my,float partial){
                motion.update(active&&isHoveredOrFocused());
                float depression=(float)depressionForClose.applyAsDouble(motion.depression());
                EconomyStyle.headerClose(g,getX(),getY(),getWidth(),getHeight(),active,motion.hover(),depression);
            }
        };
        widget.setTooltip(Tooltip.create(label));
        return widget;
    }

    static Button settingsButton(int x,int y,Runnable open,java.util.function.BooleanSupplier pressed){
        return gearButton(x,y,EconomyStyle.HEADER_CLOSE_WIDTH,EconomyStyle.HEADER_HEIGHT,HEADING,open,true,pressed);
    }

    private static Button gearButton(int x,int y,int size,Component label,Runnable open,java.util.function.BooleanSupplier pressed){
        return gearButton(x,y,size,size,label,open,false,pressed);
    }

    private static Button gearButton(int x,int y,int w,int h,Component label,Runnable open,boolean header,java.util.function.BooleanSupplier pressed){
        var widget = new Button(x, y, w, h, label, b -> open.run(), narration -> narration.get()) {
            private final EconomyStyle.Motion motion = new EconomyStyle.Motion();

            @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput) {
                motion.press();
                super.onPress(ceInput);
            }

            @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float partialTick) { try(var layoutPreview=com.sss.cryptoeconomy.client.UiEditBridge.namedWidget(g,header?"laptop.settings.gear":"laptop.hud_position.gear",getX(),getY(),getWidth(),getHeight(),true)){
                motion.update(active && isHoveredOrFocused());
                int depth = EconomyStyle.buttonDepth(width,height);
                int travel = header ? (active ? Math.max(0,depth-(EconomyStyle.theme().light()?0:1)) : 0) : 2;
                float depression=pressed.getAsBoolean()?1f:motion.depression();
                int shift=Math.round(depression*travel);
                int color=header?GamblingTheme.economyButton(g,getX(),getY(),width,height,active,false,motion.hover(),depression,0)
                    : EconomyStyle.button(g,getX(),getY(),width,height,depression>.5f,false,active,motion.hover());
                int left = getX() + (width - 9) / 2;
                int top = getY() + (height - depth - 9) / 2 + shift;
                for (int row = 0; row < GEAR.length; row++) {
                    for (int col = 0; col < GEAR[row].length(); col++) {
                        if (GEAR[row].charAt(col) == '#')
                            g.fill(left + col, top + row, left + col + 1, top + row + 1, color);
                    }
                }
            }}
        };
        widget.setTooltip(Tooltip.create(label));
        return widget;
    }
}

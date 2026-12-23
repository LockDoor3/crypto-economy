package com.sss.cryptoeconomy;

import com.sss.cryptoeconomy.client.EconomyStyle;
import com.sss.gambling.GamblingTheme;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraftforge.fml.ModList;

/** In-menu preferences view: the same global theme choices and swatches as Gambling. */
final class LaptopThemePicker {
    private static final Component HEADING = Component.translatable("crypto_economy.laptop.settings");
    private static final Component THEME_TITLE = Component.translatable("gambling.settings.theme");
    private static final EconomyStyle.Theme[] THEMES = EconomyStyle.Theme.values();
    private static final String CREDIT_PREFIX="by ", AUTHOR="SSS_Loc";
    private static final String CREDIT = CREDIT_PREFIX + AUTHOR + ModList.get().getModContainerById(CryptoEconomy.ID)
            .map(mod -> " \u2022 v" + mod.getModInfo().getVersion()).orElse("");
    private static final int GAP = 4;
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
    private final int x, y, width, height, bodyTop, bodyHeight, pad, footerY;
    private final AuthorCreditGesture creditGesture=new AuthorCreditGesture();
    private final GamblingTheme.AuthorCelebration celebration=new GamblingTheme.AuthorCelebration();
    private final boolean compact;

    LaptopThemePicker(Font font, int x, int y, int width, int height, Runnable back, Runnable balancePosition) {
        this.font = font;
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        pad = width >= 280 ? 14 : 9;
        int available = width - 2 * pad;
        int fitting = Math.max(1, (available + GAP) / (30 + GAP));
        int columns = fitting >= THEMES.length ? THEMES.length : fitting >= 2 ? 2 : 1;
        int rows = (THEMES.length + columns - 1) / columns;
        compact=height<165;
        boolean tight=height<124;
        int toggleHeight=tight?12:compact?13:17,toggleGap=tight?1:compact?2:3;
        int header=compact?22:29,panelPad=tight?12:compact?13:22;
        int footerRoom=font.lineHeight+(tight?2:5);
        footerY=y+height-font.lineHeight-(tight?1:3);
        int rowHeight=Math.max(tight?11:compact?12:15,Math.min(34,
                (height-header-panelPad-3*(toggleHeight+toggleGap)-footerRoom-(rows-1)*GAP)/rows));
        bodyTop=y+header;
        bodyHeight=panelPad+rows*rowHeight+(rows-1)*GAP;
        widgets.add(EconomyStyle.widget(x + width - pad - 56, y + (compact?4:6), 56, 17,
            Component.translatableWithFallback("crypto_economy.mining_payout.back", "Back"), b -> back.run()));

        int strips = available - (columns - 1) * GAP;
        for (int i = 0; i < THEMES.length; i++) {
            int column = i % columns, row = i / columns;
            int left = strips * column / columns;
            int cardWidth = strips * (column + 1) / columns - left;
            widgets.add(themeButton(x + pad + left + column * GAP, bodyTop + (compact?12:16) + row * (rowHeight + GAP),
                cardWidth, rowHeight, THEMES[i]));
        }
        widgets.add(EconomyStyle.widget(x + pad, bodyTop + bodyHeight + toggleGap, available, toggleHeight,
            pricesLabel(), b -> {
                CryptoEconomy.OUTSIDE_PRICES.set(!CryptoEconomy.OUTSIDE_PRICES.get());
                UnifiedConfig.clientSpec().save();
                b.setMessage(pricesLabel());
            }));
        int balanceY=bodyTop+bodyHeight+2*toggleGap+toggleHeight;
        int gearSpace = toggleHeight + GAP;
        var balance = EconomyStyle.rowLabelWidget(x+pad,balanceY,available-gearSpace,toggleHeight,gearSpace,
            balanceLabel(),b->{
                CryptoEconomy.SHOW_BALANCE_HUD.set(!CryptoEconomy.SHOW_BALANCE_HUD.get());
                UnifiedConfig.clientSpec().save();
                refreshBalanceButton(b);
            });
        refreshBalanceButton(balance);
        widgets.add(balance);
        widgets.add(gearButton(x+pad+available-toggleHeight,balanceY,toggleHeight,
                Component.translatable("crypto_economy.laptop.hud_position_title"),balancePosition));
        var style=EconomyStyle.widget(x+pad,balanceY+toggleHeight+toggleGap,available,toggleHeight,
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

    void show(boolean visible, boolean interactive) {
        if(!visible){creditGesture.reset();celebration.clear();}
        for (Button widget : widgets) {
            widget.visible = visible;
            widget.active = visible && interactive;
        }
    }

    void render(GuiGraphics g) {
        var p = EconomyStyle.theme();
        String text = font.plainSubstrByWidth(HEADING.getString(), Math.max(0, width - 2 * pad - 62));
        g.drawString(font, text, x + pad, y + 10, p.accent(), !p.light());
        EconomyStyle.panel(g, x + pad - 6, bodyTop, width - 2 * pad + 12, bodyHeight,
            p.panel(), p.border());
        String themeTitle = font.plainSubstrByWidth(THEME_TITLE.getString(), Math.max(0, width - 2 * pad));
        g.drawString(font, themeTitle, x + pad, bodyTop + (compact?2:4), p.text(), !p.light());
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
        long now=net.minecraft.Util.getMillis();
        if(creditGesture.click(now))celebration.start(now);
        return true;
    }

    void renderCelebration(GuiGraphics g){
        celebration.draw(g,net.minecraft.Util.getMillis(),x,y,width,height,g.guiWidth(),g.guiHeight());
    }

    private void renderCredit(GuiGraphics g, EconomyStyle.Palette p) {
        int textWidth = font.width(CREDIT);
        float scale = creditScale(textWidth);
        g.pose().pushPose();
        try {
            g.pose().translate(x + width - pad, footerY, 0);
            g.pose().scale(scale, scale, 1);
            long now=net.minecraft.Util.getMillis();
            if(celebration.hasGlow(now))drawCreditGlow(g,now,-textWidth+font.width(CREDIT_PREFIX),false);
            g.drawString(font, CREDIT, -textWidth, 0, p.muted(), !p.light());
            if(celebration.hasGlow(now))drawCreditGlow(g,now,-textWidth+font.width(CREDIT_PREFIX),true);
        } finally {
            g.pose().popPose();
        }
    }

    private void drawCreditGlow(GuiGraphics g,long now,int left,boolean foreground){
        int span=font.width(AUTHOR);
        int px=left;
        for(int i=0;i<AUTHOR.length();i++){
            String glyph=AUTHOR.substring(i,i+1);
            int advance=font.width(glyph);
            var glow=celebration.creditGlow(now,(px-left+advance*.5f)/Math.max(1,span));
            if(foreground){
                if(glow.highlight()>=4)g.drawString(font,glyph,px,0,EconomyStyle.alpha(glow.color(),glow.highlight()),false);
            }else if(glow.halo()>=4){
                int spread=glow.radius();
                for(int d=spread;d>0;d--){
                    int alpha=Math.round(glow.halo()*(spread+1f-d)/(spread+1f));
                    if(alpha<4)continue;
                    int ink=EconomyStyle.alpha(glow.color(),alpha);
                    g.drawString(font,glyph,px-d,0,ink,false);
                    g.drawString(font,glyph,px+d,0,ink,false);
                    g.drawString(font,glyph,px,-d,ink,false);
                    g.drawString(font,glyph,px,d,ink,false);
                }
            }
            px+=advance;
        }
    }

    private Button themeButton(int x, int y, int w, int h, EconomyStyle.Theme theme) {
        return new Button(x, y, w, h, theme.label(), b -> {
            if (EconomyStyle.currentTheme() != theme) EconomyStyle.setTheme(theme);
        }, narration -> narration.get()) {
            private final EconomyStyle.Motion motion = new EconomyStyle.Motion();

            @Override public void onPress() {
                motion.press();
                super.onPress();
            }

            @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partialTick) {
                motion.update(active && isHoveredOrFocused());
                var live = EconomyStyle.theme();
                var preview = EconomyStyle.palette(theme);
                boolean selected = theme == EconomyStyle.currentTheme();
                int bx = getX(), by = getY();
                int shift = Math.round(motion.depression() * 2);
                int color = GamblingTheme.economyPanelButton(g,bx,by,w,h,active,selected,
                    motion.hover(),motion.depression() > .5f ? 1f : 0f,0);
                if (h < 20) {
                    String compact = font.plainSubstrByWidth(getMessage().getString(), Math.max(1,w-5));
                    int textY = by + Math.max(1,(h-EconomyStyle.buttonDepth(w,h)-font.lineHeight)/2) + shift;
                    g.drawString(font, compact, bx + (w-font.width(compact))/2, textY, color, !live.light());
                    return;
                }
                int band = Math.max(2, Math.min(7, (w - 10) / 3));
                int left = bx + (w - 3 * band) / 2;
                int swatchHeight = h < 26 ? 4 : 6;
                int gap = h < 26 ? 3 : 4;
                int contentHeight = swatchHeight + gap + font.lineHeight;
                int swatchTop = by + Math.max(1, (h - EconomyStyle.buttonDepth(w, h) - contentHeight) / 2) + shift;
                EconomyStyle.panel(g, left - 1, swatchTop - 1, 3 * band + 2, swatchHeight + 2,
                    preview.window(), selected ? live.accent() : live.muted());
                g.fill(left + band, swatchTop, left + band * 2, swatchTop + swatchHeight, preview.panel());
                g.fill(left + band * 2, swatchTop, left + band * 3, swatchTop + swatchHeight, preview.accent());

                String label = getMessage().getString();
                int textWidth = font.width(label);
                float scale = Math.min(1, (w - 6) / (float) Math.max(1, textWidth));
                g.pose().pushPose();
                g.pose().translate(bx + w / 2f, swatchTop + swatchHeight + gap, 0);
                g.pose().scale(scale, scale, 1);
                g.drawString(font, label, -textWidth / 2, 0, color, !live.light());
                g.pose().popPose();
            }
        };
    }

    static Button settingsButton(int x,int y,Runnable open){
        return gearButton(x,y,EconomyStyle.HEADER_CLOSE_WIDTH,EconomyStyle.HEADER_HEIGHT,HEADING,open,true);
    }

    private static Button gearButton(int x,int y,int size,Component label,Runnable open){
        return gearButton(x,y,size,size,label,open,false);
    }

    private static Button gearButton(int x,int y,int w,int h,Component label,Runnable open,boolean header){
        var widget = new Button(x, y, w, h, label, b -> open.run(), narration -> narration.get()) {
            private final EconomyStyle.Motion motion = new EconomyStyle.Motion();

            @Override public void onPress() {
                motion.press();
                super.onPress();
            }

            @Override protected void renderWidget(GuiGraphics g, int mx, int my, float partialTick) {
                motion.update(active && isHoveredOrFocused());
                int depth = EconomyStyle.buttonDepth(width,height);
                int travel = header ? (active ? Math.max(0,depth-(EconomyStyle.theme().light()?0:1)) : 0) : 2;
                int shift = Math.round(motion.depression()*travel);
                int color = header ? EconomyStyle.button(g,getX(),getY(),width,height,false,active,motion)
                    : EconomyStyle.button(g,getX(),getY(),width,height,
                            motion.depression()>.5f,false,active,motion.hover());
                int left = getX() + (width - 9) / 2;
                int top = getY() + (height - depth - 9) / 2 + shift;
                for (int row = 0; row < GEAR.length; row++) {
                    for (int col = 0; col < GEAR[row].length(); col++) {
                        if (GEAR[row].charAt(col) == '#')
                            g.fill(left + col, top + row, left + col + 1, top + row + 1, color);
                    }
                }
            }
        };
        widget.setTooltip(Tooltip.create(label));
        return widget;
    }
}

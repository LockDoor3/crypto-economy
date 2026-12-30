package com.sss.cryptoeconomy.client;

import com.sss.gambling.GamblingTheme;
import java.util.Locale;
import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

/** Shared laptop application chrome, backed by the bundled Gambling client preferences. */
public final class EconomyStyle {
    public enum Theme {
        BLUE, GRAY, PURPLE, GREEN, NETHERITE;
        public String key() { return name().toLowerCase(Locale.ROOT); }
        public Component label() { return Component.translatable("gambling.settings.theme." + key()); }
    }

    public record Palette(boolean light, int window, int panel, int inset, int button,
            int hover, int pressed, int selected, int disabled, int text, int muted,
            int border, int accent, int positive, int negative, int shadow) {}

    public static Theme currentTheme() { return Theme.valueOf(GamblingTheme.economyThemeKey()); }
    public static void setTheme(Theme value) { GamblingTheme.setEconomyTheme(value.name()); }
    /** Additional colors used by the shared raised-button painter. */
    public record ThemePaint(Palette palette,int selectedDepth,int selectedText,int panelDepth) {}

    // Scoped to the settings render call on the client thread. Never changes the actual config.
    private static ThemeTransition.Frame settingsFrame;
    public static ThemeTransition.Frame settingsFrame(){return settingsFrame;}
    public static ThemeTransition.Frame swapSettingsFrame(ThemeTransition.Frame value){
        ThemeTransition.Frame previous=settingsFrame;settingsFrame=value;return previous;
    }
    public static ThemePaint paint(Theme value){return GamblingTheme.economyThemePaint(value.name());}
    public static Palette theme() {
        return settingsFrame==null?GamblingTheme.economyPalette(null):settingsFrame.paint().palette();
    }
    public static Palette palette(Theme value) { return GamblingTheme.economyPalette(value.name()); }

    public static double ease(double progress) { return GamblingTheme.ease(progress); }
    public static int mix(int from, int to, float weight) {
        return GamblingTheme.mix(from, to, Math.max(0, Math.min(1, weight)));
    }
    public static int alpha(int color, int alpha) {
        return (color & 0xFFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }

    /** Fixed neutral dim behind the application, unrelated to the selected palette. */
    public static void worldBackdrop(GuiGraphicsExtractor g, int width, int height) {
        worldBackdrop(g, width, height, 1);
    }
    public static void worldBackdrop(GuiGraphicsExtractor g, int width, int height, double opacity) {
        int darkness = (int) Math.round(180 * Math.max(0, Math.min(1, opacity)));
        if (darkness != 0) g.fill(0, 0, width, height, darkness << 24);
    }

    public static void window(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        window(g, x, y, w, h, 1);
    }
    public static void window(GuiGraphicsExtractor g, int x, int y, int w, int h, double opacity) {
        GamblingTheme.economyWindow(g, x, y, w, h, (float) Math.max(0, Math.min(1, opacity)));
    }
    public static void panel(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int edge) {
        GamblingTheme.economyPanel(g, x, y, w, h, fill, edge);
    }
    public static int button(GuiGraphicsExtractor g, int x, int y, int w, int h,
            boolean hovered, boolean pressed, boolean selected, boolean enabled) {
        return button(g, x, y, w, h, pressed, selected, enabled, hovered ? 1f : 0f);
    }
    public static int button(GuiGraphicsExtractor g, int x, int y, int w, int h,
            boolean pressed, boolean selected, boolean enabled, float hover) {
        return button(g, x, y, w, h, pressed, selected, enabled, hover, 0);
    }
    public static int button(GuiGraphicsExtractor g, int x, int y, int w, int h,
            boolean pressed, boolean selected, boolean enabled, float hover, int accentOverride) {
        return GamblingTheme.economyButton(g, x, y, w, h, enabled, selected,
                clamp(hover), pressed ? 1f : 0f, accentOverride);
    }

    public static int button(GuiGraphicsExtractor g, int x, int y, int w, int h,
            boolean selected, boolean enabled, Motion motion) {
        return button(g, x, y, w, h, selected, enabled, motion, 0);
    }
    public static int button(GuiGraphicsExtractor g, int x, int y, int w, int h,
            boolean selected, boolean enabled, Motion motion, int accentOverride) {
        return GamblingTheme.economyButton(g, x, y, w, h, enabled, selected,
                motion.hover(), motion.depression(), accentOverride);
    }

    public static void label(GuiGraphicsExtractor g, Font font, Component message, int x, int y, int color) {
        com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, message.getVisualOrderText(), x, y, color, !theme().light());
    }

    /** Generic themed widget with the same eased hover and short press as Gambling. */
    public static Button widget(int x, int y, int w, int h, Component message, Button.OnPress action) {
        return widget(x, y, w, h, message, false, action);
    }
    public static Button widget(int x, int y, int w, int h,
            Component message, boolean selected, Button.OnPress action) {
        return rowLabelWidget(x, y, w, h, 0, message, selected, action);
    }

    /** The same native-style widget, with per-control motion retained across a screen rebuild. */
    public static Button widget(int x,int y,int w,int h,Component message,boolean selected,Button.OnPress action,Motion retainedMotion){
        return rowLabelWidget(x,y,w,h,0,message,selected,action,null,java.util.Objects.requireNonNull(retainedMotion));
    }

    /** Identical native-style widget, clipped to a scroll viewport supplied by its owning screen. */
    public static Button viewportWidget(int x,int y,int w,int h,Component message,boolean selected,Button.OnPress action,
                                        Motion retainedMotion,java.util.function.Supplier<int[]> viewport){
        return rowLabelWidget(x,y,w,h,0,message,selected,action,null,java.util.Objects.requireNonNull(retainedMotion),viewport);
    }

    /** Center on a full row without extending the leading button's hit area into a trailing control. */
    public static Button rowLabelWidget(int x, int y, int w, int h, int trailingSpace,
            Component message, Button.OnPress action) {
        return rowLabelWidget(x, y, w, h, trailingSpace, message, false, action);
    }

    public static Button navigationWidget(int x,int y,int w,int h,Component message,Button.OnPress action,
            java.util.function.BooleanSupplier forcedPressed){
        return rowLabelWidget(x,y,w,h,0,message,false,action,forcedPressed);
    }

    private static Button rowLabelWidget(int x,int y,int w,int h,int trailingSpace,
            Component message,boolean selected,Button.OnPress action){
        return rowLabelWidget(x,y,w,h,trailingSpace,message,selected,action,null);
    }

    private static Button rowLabelWidget(int x, int y, int w, int h, int trailingSpace,
            Component message, boolean selected, Button.OnPress action,java.util.function.BooleanSupplier forcedPressed) {
        return rowLabelWidget(x,y,w,h,trailingSpace,message,selected,action,forcedPressed,new Motion());
    }

    private static Button rowLabelWidget(int x,int y,int w,int h,int trailingSpace,
            Component message,boolean selected,Button.OnPress action,java.util.function.BooleanSupplier forcedPressed,Motion retainedMotion){
        return rowLabelWidget(x,y,w,h,trailingSpace,message,selected,action,forcedPressed,retainedMotion,null);
    }
    private static Button rowLabelWidget(int x,int y,int w,int h,int trailingSpace,
            Component message,boolean selected,Button.OnPress action,java.util.function.BooleanSupplier forcedPressed,Motion retainedMotion,
            java.util.function.Supplier<int[]> viewport){
        return new Button(x, y, w, h, message, action, narration -> narration.get()) {
            private final Motion motion = retainedMotion;
            @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput) {
                motion.press();
                super.onPress(ceInput);
            }
            @Override protected void extractTooltipForNextRenderPass(GuiGraphicsExtractor g,int mx,int my){
                int[] clip=viewport==null?null:viewport.get();
                if(clip==null||getX()>=clip[0]&&getY()>=clip[1]&&getX()+getWidth()<=clip[2]&&getY()+getHeight()<=clip[3])super.extractTooltipForNextRenderPass(g,mx,my);
            }
            @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
                int[] clip=viewport==null?null:viewport.get();
                if(clip!=null)g.enableScissor(clip[0],clip[1],clip[2],clip[3]);
                try{
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
                motion.update(active && isHoveredOrFocused());
                var font = Minecraft.getInstance().font;
                float depression=forcedPressed!=null&&forcedPressed.getAsBoolean()?1f:motion.depression();
                int color = GamblingTheme.economyButton(g, getX(), getY(), width, height,
                        active, selected, motion.hover(), depression, 0);
                String label = font.plainSubstrByWidth(getMessage().getString(), Math.max(0, width - 6));
                int textY = getY() + (height - buttonDepth(width, height) - 8) / 2
                        + Math.round(depression * Math.max(0, buttonDepth(width, height) - (theme().light() ? 0 : 1)));
                int labelWidth = font.width(label);
                int labelX = (width + trailingSpace - labelWidth) / 2;
                // Prefer a complete readable label over exact alignment on very narrow screens.
                if (trailingSpace > 0) labelX = Math.min(labelX, Math.max(3, width - 3 - labelWidth));
                com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, label, getX() + labelX, textY, color, !theme().light());
            
        } } finally {if(clip!=null)g.disableScissor();} }
        };
    }

    public static Button closeNavigationWidget(int x,int y,int w,int h,Component message,MenuNavigationPress nav,String key,java.util.function.BooleanSupplier valid,Runnable action) {
        return new Button(x,y,w,h,message,b->{},narration->narration.get()) {
            private final Motion motion = new Motion();
            @Override public void onPress(net.minecraft.client.input.InputWithModifiers ceInput) {
                if (!active || !visible) return;
                if (ceInput instanceof net.minecraft.client.input.MouseButtonEvent mouse) {
                    if (GuiInput.legacyButton(mouse.button()) == 0 && nav.requestClose(key,valid,action)) motion.press();
                } else if (ceInput instanceof net.minecraft.client.input.KeyEvent keyEvent && keyEvent.isSelection()) {
                    nav.closeNow(key,valid,action);
                }
            }
            @Override protected void extractContents(GuiGraphicsExtractor g, int mx, int my, float partialTick) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",getX(),getY(),getWidth(),getHeight())) {
                motion.update(active && isHoveredOrFocused());
                var font = Minecraft.getInstance().font;
                float depression=nav.closeDepression(key,motion.depression());
                int color = GamblingTheme.economyButton(g, getX(), getY(), width, height,
                        active, false, motion.hover(), depression, 0);
                String label = font.plainSubstrByWidth(getMessage().getString(), Math.max(0, width - 6));
                int textY = getY() + (height - buttonDepth(width, height) - 8) / 2
                        + Math.round(depression * Math.max(0, buttonDepth(width, height) - (theme().light() ? 0 : 1)));
                int labelWidth = font.width(label);
                int labelX = (width - labelWidth) / 2;
                com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, label, getX() + labelX, textY, color, !theme().light());

        }}
        };
    }

    /** Shared right-hand chrome, matching the Gambling close button. */
    public static final int HEADER_CLOSE_WIDTH = 19, HEADER_HEIGHT = 18;
    public static final int HEADER_TOP = 7, HEADER_RIGHT = 8, HEADER_GAP = 6;

    public static void headerClose(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean active,
            float hover, float depression) {
        try(var layoutPreview=UiEditBridge.widget(g,x,y,w,h,true)){int ink = GamblingTheme.economyButton(g, x, y, w, h, active, false, hover, depression, 0);
        headerCloseGlyph(g, x, y, w, h, ink, active ? depression : 0F);}
    }

    public static void headerCloseGlyph(GuiGraphicsExtractor g, int x, int y, int w, int h, int ink, float depression) {
        GamblingTheme.closeGlyph(g,x,y,w,h,buttonDepth(w,h),
                GamblingTheme.economyButtonOffset(w,h,true,depression),ink);
    }

    public static int buttonDepth(int w, int h) {
        return Math.max(0, Math.min(theme().light() ? 1 : 3, Math.min(w, h) / 4));
    }

    /** Per-control animation state, for screens which render their own control hitboxes. */
    public static final class Motion {
        private long frame = Util.getMillis();
        private long pressedAt = Long.MIN_VALUE;
        private float hover, depression;
        public void press() { pressedAt = Util.getMillis(); }
        public void update(boolean pointed) {
            long now = Util.getMillis();
            float fraction = (float) -Math.expm1(-Math.max(0, now - frame) / 46.0);
            hover += ((pointed ? 1 : 0) - hover) * fraction;
            depression += ((pressedAt != Long.MIN_VALUE && now - pressedAt < 70 ? 1 : 0)
                    - depression) * fraction;
            frame = now;
        }
        public float hover() { return hover; }
        public float depression() { return depression; }
    }

    private static float clamp(float value) { return Math.max(0, Math.min(1, value)); }
    private EconomyStyle() {}
}

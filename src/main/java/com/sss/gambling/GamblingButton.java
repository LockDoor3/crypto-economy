package com.sss.gambling;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

class GamblingButton extends Button {
    private static final String[][] ICONS = {
            {"...##...", "..#..#..", ".#....#.", "#......#", ".#....#.", ".#.##.#.", ".#.##.#.", ".######."},
            {"....####", "......##", ".....#.#", "..#.#...", ".#.#....", "#.......", "#.......", "########"},
            {".######.", "#..##..#", "#..##..#", "###..###", "###..###", "#..##..#", "#..##..#", ".######."},
            {"...##...", "..####..", ".##..##.", "##.##.##", "...##...", "...##...", "...##...", "..####.."},
            {"#..#..#.", "........", ".#..#..#", "........", "#..#..#.", "........", ".#..#..#", "........"},
            {".######.", "#......#", "#......#", "########", "#..##..#", "#......#", "#......#", ".######."},
            {".######.", "#..#...#", "#..#...#", "#..###.#", "#......#", "#......#", "#......#", ".######."},
            {"........", ".######.", "##.#..##", ".#.#..#.", ".#.#..#.", "##.#..##", ".######.", "........"},
            {"...##...", ".######.", ".##..##.", "##....##", "##....##", ".##..##.", ".######.", "...##..."},
            {"########", "#......#", "#.#.##.#", "#.#....#", "#.###..#", "#......#", "########", "..#..#.."},
            {"......##", "......##", "...##.##", "...##.##", "##.##.##", "##.##.##", "##.##.##", "########"},
            {"..####..", ".#....#.", "##.##.##", "#.#..#.#", "#.#..#.#", "##.##.##", ".#....#.", "..####.."}
    };
    private final boolean primary;
    private int icon = -1;
    private int tileColor;
    private boolean mineTile;
    private boolean raised, persistentLip;
    private boolean framedSelectionStyle;
    private int framedSelectedSurface;
    private boolean fitLabel;
    private int labelOffsetX;
    private boolean wrapLabel;
    private boolean lightning, homeCard, symbolOnly, closeGlyph;
    private java.util.function.DoubleUnaryOperator closeMotion;
    private GamblingButton infoOwner;
    private Component continuation;
    private GamblingPalette preview;
    private float navigation;
    private float selection;
    private float press;
    private boolean heldHoverPulse;
    private final GamblingPressMotion pressMotion=new GamblingPressMotion(Util.getMillis());
    private java.util.function.BooleanSupplier menuPressed;
    private long last = Util.getMillis();
    private long pulseAt;
    private int pulseDuration;
    private float hover;

    GamblingButton(int x, int y, int w, int h, Component label, boolean primary, OnPress action) {
        super(x, y, w, h, label, action, DEFAULT_NARRATION);
        this.primary = primary;
    }

    void setIcon(int icon) {
        this.icon = icon;
    }

    void raised() { raised = true; }

    void persistentLip() { persistentLip = true; }

    /** Opt in to a persistent bottom edge; a zero fill keeps the theme's selected color. */
    void framedSelection(int selectedSurface) {
        framedSelectionStyle = true;
        framedSelectedSurface = selectedSurface == 0 ? 0 : selectedSurface | 0xff000000;
        raised();
    }

    void fitLabel() { fitLabel = true; }

    void offsetLabelX(int pixels) { labelOffsetX = pixels; }

    void wrapLabel() { wrapLabel = true; }

    void lightning() { lightning = true; } GamblingButton symbolOnly(){symbolOnly=true;return this;}

    void closeGlyph() { closeGlyph=true;symbolOnly=true; }
    GamblingButton closePress(java.util.function.DoubleUnaryOperator amount){closeMotion=amount;return this;}

    void info(GamblingButton owner) { infoOwner = owner; }

    void card(int icon, Component continuation) {
        setIcon(icon);
        homeCard = true;
        this.continuation = continuation;
    }

    void setTileColor(int color) { tileColor = color; mineTile = true; }

    void navigation(float strength) { navigation = strength; }

    void selected(boolean value) { selection = value ? 1 : 0; }
    void themePreview(GamblingPalette theme) {
        preview = theme;
        raised();
        fitLabel();
    }

    void enableHeldHoverPulse() { heldHoverPulse = true; }

    void updateHeldHoverPulse(int x, int y, boolean leftHeld, long now) {
        if (heldHoverPulse) pressMotion.held(active&&visible&&isMouseOver(x,y),leftHeld,now);
    }

    void inheritPress(GamblingButton previous){
        if(previous!=null)pressMotion.inherit(previous.pressMotion);
    }
    GamblingButton menuPress(java.util.function.BooleanSupplier pressed){menuPressed=pressed;return this;}

    // These Minecraft versions share onPress() between mouse and keyboard.
    // Scope the source to the vanilla click dispatch; never invoke an action ourselves.
    private boolean mouseActivation;
    @Override public void onClick(double x,double y) {
        mouseActivation=true;
        try { super.onClick(x,y); }
        finally { mouseActivation=false; }
    }

    @Override public void onPress() {
        if(active&&visible)pressMotion.press(Util.getMillis(),mouseActivation);
        super.onPress();
    }

    void pulse(long now, int duration) { pulseAt = now; pulseDuration = duration; }

    void copyPulse(GamblingButton previous) {
        if (previous != null) pulse(previous.pulseAt, previous.pulseDuration);
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mx, int my, float partial) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.widget(g,getX(),getY(),getWidth(),getHeight(),symbolOnly||lightning||mineTile||infoOwner!=null)) {
        var theme = GamblingTheme.palette();
        long now = Util.getMillis();
        boolean animated = true;
        float dt = animated ? (float) -Math.expm1(-(now - last) / 46.0) : 1;
        boolean pointed = infoOwner == null ? isHoveredOrFocused() : isFocused() || infoHit(mx, my);
        hover += ((active && pointed ? 1 : 0) - hover) * dt;
        float selected = preview == null ? selection : preview == theme ? 1 : 0;
        if (raised) navigation += ((active || wrapLabel ? selected : 0) - navigation) * dt;
        press=pressMotion.update(now,menuPressed!=null&&menuPressed.getAsBoolean());
        last = now;
        if (infoOwner != null) {
            var font = Minecraft.getInstance().font;
            int accent = GamblingCards.gameColor(infoOwner.icon);
            int color = GamblingTheme.mix(GamblingCards.textAccent(accent), theme.text, .24f + hover * .50f);
            float cx = getX() + width / 2f, cy = getY() + height / 2f;
            g.pose().pushPose();
            try {
                infoOwner.applyCardScale(g);
                if (hover > .02f) GamblingShapes.rect(g, cx - 6, cy - 6, 12, 12, 6,
                        GamblingMesh.alpha(accent, (int) (38 * hover)));
                GamblingMesh.draw(g, mesh -> mesh.arc(cx, cy, 4.65, 5.45, 0, 1, 0, 24, phase -> color));
                GamblingTheme.drawCentered(g, font, "i", Math.round(cx), Math.round(cy - 4), color);
            } finally {
                g.pose().popPose();
            }
            return;
        }
        if (homeCard) {
            renderCard(g);
            return;
        }
        if(closeGlyph){
            GamblingCards.closeButton(g,new GamblingCards.Box(getX(),getY(),width,height),active,hover,closeMotion==null?press:(float)closeMotion.applyAsDouble(press));
            return;
        }
        if (lightning) {
            renderLightning(g, theme);
            return;
        }
        float glow = animated && pulseAt != 0 && now - pulseAt < pulseDuration
                ? (float) Math.sin(Math.PI * (now - pulseAt) / (double) pulseDuration) : 0;
        int depth = persistentLip ? lipDepth() : Math.min(mineTile ? 4 : framedSelectionStyle || !theme.flat() ? 3 : 1,
                Math.max(1, height / 4));
        int textColor = !active ? theme.secondaryText() : theme.text;
        if (mineTile) {
            boolean safe = tileColor == theme.safeTile();
            int key = safe ? theme.safeGlow() : theme.lossGlow();
            int tileFace = theme.flat() && tileColor == theme.card ? theme.inset() : tileColor;
            int surface = GamblingTheme.mix(GamblingTheme.mix(tileFace, theme.hover, hover), key, glow * .30f);
            if (glow > 0) GamblingShapes.softGlow(g, getX(), getY(), width, height, width * .12f,
                    key, 2, 2, glow * .7f);
            GamblingShapes.raised(g, getX(), getY(), width, height, width * .12f, depth, press * (depth - 1),
                    safe || !active ? GamblingTheme.mix(theme.tileDepth(), tileColor, .45f) : theme.tileDepth(),
                    surface, GamblingTheme.mix(surface, theme.text, .055f));
            textColor = safe ? theme.winText() : tileColor == theme.explodedTile() ? theme.primaryText()
                    : tileColor == theme.mineTile() ? theme.loss() : textColor;
        } else if (framedSelectionStyle) {
            textColor = renderFramedSelection(g, theme, selected, depth);
        } else if (persistentLip) {
            textColor = renderLipButton(g, theme, depth);
        } else if (theme.flat()) {
            boolean selectedFace = active && (primary || navigation >= .55f);
            textColor = GamblingTheme.economyButton(g, getX(), getY(), width, height,
                    active, selectedFace, hover, press, 0);
        } else {
            float highlight = active ? primary ? 1 : navigation : 0;
            int surface = GamblingTheme.mix(active ? theme.raised() : theme.disabled(), theme.active, highlight);
            surface = GamblingTheme.mix(surface, theme.flat() && highlight >= .55f
                    ? theme.primaryHover() : theme.buttonHover(), hover * .15f);
            int shadow = GamblingTheme.mix(icon >= 0 || active ? theme.navDepth() : theme.raisedDepth(),
                    theme.selectedDepth(), highlight);
            GamblingShapes.raised(g, getX(), getY(), width, height, 5, depth, press * (depth - .5f), shadow,
                    surface, GamblingTheme.mix(surface, theme.accent, .06f + highlight * .06f));
            if (highlight >= .55f) textColor = theme.primaryText();
        }
        var font = Minecraft.getInstance().font;
        int textY = getY() + (height - depth - 8) / 2 + Math.round(persistentLip ? lipTravel(depth) : press *
                Math.max(0, depth - (theme.flat() && !mineTile && !framedSelectionStyle ? 0 : 1)));
        if (mineTile) {
            String glyph = getMessage().getString();
            if (glyph.isEmpty()) return;
            int face = height - depth, glyphHeight = font.lineHeight - 1, measured = font.width(glyph);
            float scale = GamblingVisualLayout.mineGlyphScale(width, face, measured, glyphHeight, glow);
            if (theme.flat()) scale = Math.min(scale * 1.18f, (face - 3f) / glyphHeight);
            int ink = glow > 0 && !theme.flat() ? theme.text : textColor;
            g.pose().pushPose();
            try {
                g.pose().translate(getX() + (width - measured * scale) / 2,
                        getY() + (face - glyphHeight * scale) / 2 + press * depth, 0);
                g.pose().scale(scale, scale, 1);
                GamblingTheme.drawText(g, font, glyph, 0, 0, ink);
            } finally { g.pose().popPose(); }
            return;
        }
        if (preview != null) {
            drawPreview(g, theme, selected != 0);
            textY += 5;
        }
        boolean fit = raised || mineTile || fitLabel;
        String label = icon < 0 && fit ? getMessage().getString()
                : font.plainSubstrByWidth(getMessage().getString(), width - (icon < 0 ? 8 : 23));
        if (icon < 0) {
            if (wrapLabel && font.width(label) > width - 4) {
                int gap = -1, widest = Integer.MAX_VALUE;
                for (int split = label.indexOf(' '); split >= 0; split = label.indexOf(' ', split + 1)) {
                    int span = Math.max(font.width(label.substring(0, split)), font.width(label.substring(split + 1)));
                    if (span < widest) {
                        gap = split;
                        widest = span;
                    }
                }
                if (gap > 0) {
                    String first = label.substring(0, gap), second = label.substring(gap + 1);
                    float rows = (height - depth - 1f) / (2 * font.lineHeight);
                    float fitted = Math.min(rows, Math.min(1, (width - 4f) / widest));
                    g.pose().pushPose();
                    try {
                        g.pose().translate(getX() + width / 2f, textY + 4, 0);
                        g.pose().scale(fitted, fitted, 1);
                        GamblingTheme.drawCentered(g, font, first, 0, -9, textColor);
                        GamblingTheme.drawCentered(g, font, second, 0, 0, textColor);
                    } finally {
                        g.pose().popPose();
                    }
                    return;
                }
            }
            if (glow > 0) {
                g.pose().pushPose();
                g.pose().translate(getX() + width / 2f, textY + 4, 0);
                float zoom = 1 + glow * 0.38f;
                g.pose().scale(zoom, zoom, 1);
                GamblingTheme.drawCentered(g, font, label, 0, -4,
                        framedSelectionStyle ? textColor : theme.text);
                g.pose().popPose();
                return;
            }
            if (fit && font.width(label) > width - 2) {
                float fitted = (width - 2) / (float) font.width(label);
                g.pose().pushPose();
                g.pose().translate(getX() + width / 2f, textY + 4, 0);
                g.pose().scale(fitted, fitted, 1);
                GamblingTheme.drawCentered(g, font, label, 0, -4, textColor);
                g.pose().popPose();
            } else GamblingTheme.drawCentered(g, font, label, getX() + width / 2 + labelOffsetX, textY, textColor);
            return;
        }
        int iconColor = theme.flat() && navigation >= .55f ? theme.primaryText()
                : GamblingTheme.mix(theme.icon(), theme.iconActive(), Math.max(navigation, hover * .65f));
        if (!theme.flat() && navigation > 0.1f) {
            int haze = GamblingMesh.alpha(theme.accent, (int) (24 * navigation));
            GamblingShapes.rect(g, getX() + 3, textY - 1, 12, 10, 4, haze);
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, label, getX() + 18, textY + 1, haze, false);
        }
        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                if (ICONS[icon][row].charAt(col) == '#') {
                    int px = getX() + 5 + col;
                    g.fill(px, textY + row, px + 1, textY + row + 1, iconColor);
                }
            }
        }
        GamblingTheme.drawText(g, font, label, getX() + 18, textY,
                textColor);
    
        }}

    private int renderFramedSelection(GuiGraphics g, GamblingPalette theme, float selected, int depth) {
        // Use the choice, not focus or enabled state, to decide whether it is painted selected.
        boolean chosen = primary || selected >= .55f;
        boolean semantic = chosen && framedSelectedSurface != 0;
        // The red, black and zero bets retain their true colors when selected, in every theme.
        if (theme.flat() && !semantic) return renderLightFramedSelection(g, theme, chosen, depth);
        int shadow, face, gleam;
        if (semantic) {
            int fixed = framedSelectedSurface;
            face = active ? GamblingTheme.mix(fixed, 0xfffcf8ff, hover * .075f)
                    : GamblingTheme.mix(fixed, 0xff101018, .15f);
            shadow = GamblingTheme.mix(fixed, 0xff080811, .60f);
            gleam = GamblingTheme.mix(face, 0xfffcf8ff, .055f);
        } else {
            face = chosen ? theme.active : active ? theme.raised() : theme.disabled();
            if (active) {
                int hoverFace = chosen && theme.flat() ? theme.primaryHover() : theme.buttonHover();
                face = GamblingTheme.mix(face, hoverFace, hover * .18f);
            } else if (chosen) face = GamblingTheme.mix(face, 0xff15151d, .16f);
            shadow = chosen ? theme.selectedDepth()
                    : theme.flat() ? GamblingTheme.mix(theme.raisedDepth(), theme.secondaryText(), .38f)
                    : GamblingTheme.mix(face, 0xff080a11, .65f);
            gleam = GamblingTheme.mix(face, theme.accent, chosen ? .10f : .06f);
        }
        // When fully pressed, at least one pixel of the base remains; the label follows the face.
        float offset = press * (depth - 1);
        int x = getX(), y = getY();
        if (persistentLip) {
            int edge = semantic ? GamblingTheme.mix(face, theme.primaryText(), .17f)
                    : GamblingTheme.mix(gleam, theme.accent, .12f);
            drawButtonLip(g, theme, depth, shadow, edge, face);
        } else if (theme.flat() && !chosen && width > 2 && height - depth > 2) {
            int edge = active ? GamblingTheme.mix(theme.border, theme.accent, hover * .55f) : theme.border;
            GamblingShapes.rect(g, x, y + depth, width, height - depth, 5, shadow);
            GamblingShapes.outline(g, x, y + offset, width, height - depth, 5, edge, face);
        } else {
            GamblingShapes.raised(g, x, y, width, height, 5, depth, offset, shadow, face, gleam);
        }
        if (semantic) return 0xfffaf7fd;
        return chosen ? theme.primaryText() : active ? theme.text : theme.secondaryText();
    }

    private int renderLightFramedSelection(GuiGraphics g, GamblingPalette p, boolean chosen, int depth) {
        int accent = !chosen && framedSelectedSurface != 0 ? framedSelectedSurface : p.accent;
        int face = chosen ? GamblingTheme.mix(active ? p.panel : p.disabled(), accent,
                active ? .15f + .08f * hover : .11f)
                : active ? GamblingTheme.mix(GamblingTheme.mix(p.raised(), p.hover, .58f * hover),
                        accent, framedSelectedSurface == 0 ? 0 : .055f + .10f * hover) : p.disabled();
        int edge = GamblingTheme.mix(p.border, accent,
                chosen ? active ? .67f + .15f * hover : .55f : active ? .46f * hover : 0);
        int shadow = chosen ? GamblingTheme.mix(p.raisedDepth(), accent, .40f) : p.raisedDepth();
        if (persistentLip) {
            drawButtonLip(g, p, depth, shadow, edge, face);
        } else {
            float offset = press * (depth - 1);
            GamblingShapes.rect(g, getX(), getY() + depth, width, height - depth, 5, shadow);
            if (width > 2 && height - depth > 2) {
                GamblingShapes.outline(g, getX(), getY() + offset, width, height - depth, 5, edge, face);
            } else {
                GamblingShapes.rect(g, getX(), getY() + offset, width, height - depth, 5, face);
            }
        }
        return chosen ? GamblingTheme.mix(accent, p.text, .38f) : active ? p.text : p.secondaryText();
    }

    private int lipDepth() { return Math.min(4, Math.max(1, height / 4)); }

    private float lipTravel(int depth) { return press * Math.max(0, depth - 2); }

    private int renderLipButton(GuiGraphics g, GamblingPalette p, int depth) {
        boolean selected = primary && active;
        int face = !active ? p.disabled() : selected ? p.active : p.raised();
        if (active) face = GamblingTheme.mix(face, selected ? p.primaryHover() : p.buttonHover(), hover * (p.flat() ? .60f : .15f));
        int shadow = selected ? p.selectedDepth() : p.raisedDepth();
        int edge = p.flat() ? selected ? p.selectedDepth() : GamblingTheme.mix(p.border, p.accent, hover * .44f)
                : GamblingTheme.mix(face, p.accent, selected ? .18f : .10f);
        drawButtonLip(g, p, depth, shadow, edge, face);
        return !active ? p.secondaryText() : selected ? p.primaryText() : p.text;
    }

    /** Face never covers the last two pixels of the base at full press. */
    private void drawButtonLip(GuiGraphics g, GamblingPalette p, int depth, int shadow, int edge, int face) {
        int x = getX(), y = getY(), faceHeight = height - depth;
        int base = GamblingTheme.mix(shadow, face, p.flat() ? .28f : .34f);
        GamblingShapes.rect(g, x, y + depth, width, faceHeight, 5, base);
        GamblingShapes.outline(g, x, y + lipTravel(depth), width, faceHeight, 5, edge, face);
        if (depth >= 2 && width > 8) {
            int seam = GamblingTheme.mix(base, p.flat() ? p.secondaryText() : p.text, .15f);
            GamblingShapes.rect(g, x + 4, y + height - 2, width - 8, 1, .5f, seam);
        }
    }

    private void renderCard(GuiGraphics g) {
        var p = GamblingTheme.palette();
        var font = Minecraft.getInstance().font;
        int x = getX(), y = getY();
        int accent = GamblingCards.gameColor(icon);
        g.pose().pushPose();
        try {
            applyCardScale(g);
            GamblingCards.homeFrame(g, new GamblingCards.Box(x, y, width, height), accent, hover, press);
            int size = Math.max(8, Math.min(64, Math.min(width - 28, (height - (continuation == null ? 15 : 25)) * 2 / 3)));
            if (p.flat()) size = Math.max(8, Math.round(size * .87f));
            int titleGap = p.flat() ? 7 : 4;
            int center = x + width / 2;
            int top = y + Math.max(2, (height - size - (continuation == null ? 13 : 24)) / 2);
            int iconX = center - size / 2, iconY = top + Math.round(press * 2);
            gameIcon(g, icon, iconX, iconY, size);
            GamblingCards.text(g, font, getMessage(), center, iconY + size + titleGap, width - 8,
                    height < 55 ? 1 : 1.15f, p.text);
            if (continuation != null) {
                GamblingCards.text(g, font, continuation, center, iconY + size + titleGap + 11, width - 8, .86f, p.secondaryText());
            }
        } finally {
            g.pose().popPose();
        }
    }

    private float cardGrow() {
        return Math.min(Math.min(width, height) * .013f, 2.5f) * hover;
    }

    private void applyCardScale(GuiGraphics g) {
        float grow = cardGrow(), cx = getX() + width / 2f, cy = getY() + height / 2f;
        g.pose().translate(cx, cy, 0);
        g.pose().scale(1 + 2 * grow / width, 1 + 2 * grow / height, 1);
        g.pose().translate(-cx, -cy, 0);
    }

    private boolean infoHit(double mx, double my) {
        float grow = infoOwner.cardGrow();
        float cx = infoOwner.getX() + infoOwner.width / 2f, cy = infoOwner.getY() + infoOwner.height / 2f;
        double x = cx + (mx - cx) / (1 + 2 * grow / infoOwner.width);
        double y = cy + (my - cy) / (1 + 2 * grow / infoOwner.height);
        return x >= getX() && x < getX() + width && y >= getY() && y < getY() + height;
    }

    @Override public boolean isMouseOver(double x, double y) {
        return infoOwner == null ? super.isMouseOver(x, y) : active && visible && infoHit(x, y);
    }

    @Override protected boolean clicked(double x, double y) {
        return infoOwner == null ? super.clicked(x, y) : isMouseOver(x, y);
    }

    private static final net.minecraft.resources.ResourceLocation[] GAME_CARD_ICONS={null,
        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(GamblingApp.RESOURCE_ID,"textures/gui/game_cards/crash.png"),
        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(GamblingApp.RESOURCE_ID,"textures/gui/game_cards/roulette.png"),
        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(GamblingApp.RESOURCE_ID,"textures/gui/game_cards/upgrader.png"),
        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(GamblingApp.RESOURCE_ID,"textures/gui/game_cards/mines.png"),
        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(GamblingApp.RESOURCE_ID,"textures/gui/game_cards/cases.png"),
        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(GamblingApp.RESOURCE_ID,"textures/gui/game_cards/slots.png"),
        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(GamblingApp.RESOURCE_ID,"textures/gui/game_cards/lottery.png"),
        net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(GamblingApp.RESOURCE_ID,"textures/gui/game_cards/plinko.png")
    };

    static void gameIcon(GuiGraphics g, int game, int x, int y, int size) {
        if (game <= 0 || game >= GAME_CARD_ICONS.length) return;
        var icon = GAME_CARD_ICONS[game];
        if (!com.sss.cryptoexchange.client.CoinAtlas.drawMenuIcon(g, icon, x, y, size)) {
            g.blit(icon,x,y,size,size,0F,0F,64,64,64,64);
        }
    }

    private static final String[] BOLT = {"...##..", "..###..", ".###...", "######.", "..###..", ".###...", ".##....", "#......"};

    private void renderLightning(GuiGraphics g, GamblingPalette p) {
        int x = getX(), y = getY();
        boolean fast = selection > 0;
        int accent = GamblingCards.textAccent(p.accent);
        int surface;
        int depth = persistentLip ? lipDepth() : 3;
        if (persistentLip) {
            surface = !active ? p.disabled()
                    : fast ? GamblingTheme.mix(p.raised(), p.flat() ? p.hover : p.accent, .40f + .16f * hover)
                    : GamblingTheme.mix(p.raised(), p.hover, .43f * hover);
            int edge = GamblingTheme.mix(p.border, p.accent, !active ? 0 : fast ? .66f : .46f * hover);
            drawButtonLip(g, p, depth, fast && active ? p.selectedDepth() : p.raisedDepth(), edge, surface);
        } else if (p.flat()) {
            surface = !active ? p.disabled() : fast ? GamblingTheme.mix(p.raised(), p.hover, .74f + .22f * hover)
                    : GamblingTheme.mix(p.raised(), p.hover, .47f * hover);
            int edge = GamblingTheme.mix(p.border, p.accent, !active ? 0 : fast ? .66f : .46f * hover);
            GamblingShapes.rect(g, x, y + 3, width, height - 3, 5, p.raisedDepth());
            GamblingShapes.outline(g, x, y + press * 2, width, height - 3, 5, edge, surface);
        } else {
            surface = fast ? GamblingTheme.mix(p.card, p.accent, .24f + hover * .14f)
                    : GamblingTheme.mix(p.inset(), p.hover, .25f + hover * .17f);
            if (fast && CasesEffects.qualityGlow() > .3f)
                GamblingShapes.softGlow(g, x, y, width, height, 6, p.accent, 3, 2, .75f);
            if (!active) surface = p.disabled();
            GamblingShapes.raised(g, x, y, width, height, 5, 3, press * 2,
                    fast && active ? p.selectedDepth() : p.raisedDepth(), surface,
                    fast ? GamblingTheme.mix(surface, p.accent, .24f) : p.border);
        }
        int scale = Math.max(1, Math.min(2, (height - 5) / 8));
        int px = x + (width - 7 * scale) / 2;
        int py = y + (height - depth - 8 * scale) / 2 + Math.round(persistentLip ? lipTravel(depth) : press * 1.4f);
        int color = fast && active ? accent : p.secondaryText();
        drawBolt(g, px, py, scale, color, surface, fast);
    }

    static void drawBolt(GuiGraphics g, int px, int py, int scale, int color, int surface, boolean fast) {
        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 7; col++) {
                if (!bolt(row, col)) continue;
                boolean inner = bolt(row - 1, col) && bolt(row + 1, col) && bolt(row, col - 1) && bolt(row, col + 1);
                int ink = fast || !inner ? color : surface;
                g.fill(px + col * scale, py + row * scale, px + (col + 1) * scale, py + (row + 1) * scale, ink);
            }
        }
    }

    private static boolean bolt(int row, int col) {
        return row >= 0 && row < BOLT.length && col >= 0 && col < 7 && BOLT[row].charAt(col) == '#';
    }

    private void drawPreview(GuiGraphics g, GamblingPalette theme, boolean selected) {
        int swatch = Math.max(2, Math.min(7, (width - 10) / 3));
        int left = getX() + (width - 3 * swatch) / 2;
        int top = getY() + 5 + Math.round(press * 2);
        GamblingShapes.outline(g, left - 1, top - 1, swatch * 3 + 2, 8, 2,
                selected ? theme.accent : theme.secondary, preview.background);
        g.fill(left + swatch, top, left + 2 * swatch, top + 6, preview.panel);
        g.fill(left + 2 * swatch, top, left + 3 * swatch, top + 6, preview.accent);
    }
}

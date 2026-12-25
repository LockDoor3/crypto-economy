package com.sss.gambling;

import java.util.Locale;

enum GamblingPalette {
    BLUE(0x0B1420, 0x142536, 0x24384B, 0x225C96, 0x63B5FF, 0xE1EDFF, 0x91A9C1, 0x24384B, 0x0B1420, 0x324F66),
    GRAY(0x151719, 0x202326, 0x34383D, 0x555D66, 0xB7C0CC, 0xE8EBEF, 0xA0A7AF, 0x42474D, 0x1A1D20, 0x454B52),
    PURPLE(0x171222, 0x231B33, 0x3B2D50, 0x6946A0, 0xBB98F5, 0xEDE4FA, 0xAE9DBF, 0x4B3A61, 0x1C1529, 0x4D3B68),
    GREEN(0x0E1B17, 0x172B24, 0x254538, 0x347B59, 0x7BD9AA, 0xDCEFE5, 0x91B5A4, 0x315344, 0x12231C, 0x305A46),
    NETHERITE(0x09070D,0x151020,0x271A39,0x57357A,0xD2A9FF,0xF0E7FA,0xB4A3C8,0x44325A,0x110B19,0x3D2855);

    final int background, panel, card, active, accent, text, secondary, border, input, hover;

    GamblingPalette(int background, int panel, int card, int active, int accent, int text,
                    int secondary, int border, int input, int hover) {
        this.background = opaque(background);
        this.panel = opaque(panel);
        this.card = opaque(card);
        this.active = opaque(active);
        this.accent = opaque(accent);
        this.text = opaque(text);
        this.secondary = opaque(secondary);
        this.border = opaque(border);
        this.input = opaque(input);
        this.hover = opaque(hover);
    }

    String key() { return name().toLowerCase(Locale.ROOT); }

    boolean flat() { return false; }
    int sidebar() { return this == BLUE ? panel : mix(panel, background, .23f); }
    int inset() { return background; }
    int inputBorder() { return border; }
    int primary() { return this == BLUE ? 0xFF2478E5 : active; }
    int primaryText() { return this == BLUE ? text : 0xFFF9FAFC; }
    int primaryHover() { return buttonHover(); }
    int raised() { return this == BLUE ? 0xFF263D50 : card; }
    int disabled() { return this == BLUE ? card : mix(card, panel, .55f); }
    int buttonHover() { return this == BLUE ? accent : hover; }
    int selectionSurface() { return active; }
    int motionFill() { return primary(); }
    int secondaryText() { return secondary; }
    int accentText() { return accent; }
    int balanceSurface() { return background; }
    int balanceLabel() { return mix(accent, text, .42f); }
    int balanceDigits() { return accent; }
    int balanceGlowOpacity(boolean low) { return low ? 60 : 90; }
    int raisedDepth() { return this == BLUE ? 0xFF162633 : mix(card, shadow(), .30f); }
    int selectedDepth() { return this == BLUE ? 0xFF123C69 : mix(active, shadow(), .28f); }
    int raisedText() { return this == BLUE ? 0xFFBBCDDD : mix(text, secondary, .22f); }
    int icon() { return this == BLUE ? 0xFF7896B1 : secondary; }
    int iconActive() { return this == BLUE ? 0xFFB6E7FF : mix(accent, text, .25f); }
    int board() { return this == BLUE ? 0xFF0D1723 : mix(background, panel, .18f); }
    int tileDepth() { return this == BLUE ? 0xFF1A2B3A : raisedDepth(); }
    int tooltip() { return this == BLUE ? background : panel; }
    int tooltipBorder() { return this == BLUE ? 0xFF45627D : mix(border, accent, .25f); }
    int dialogBorder() { return this == BLUE ? 0xFF38526A : tooltipBorder(); }
    int dialFace() { return inset(); }
    int dialEdge() { return this == BLUE ? 0xFF1A2A3C : mix(background, border, .55f); }
    int dialTick(boolean major) {
        if (this == BLUE) return major ? 0xFF45627D : 0xFF273B4E;
        return mix(border, secondary, major ? .72f : .28f);
    }
    int pointer() { return this == BLUE ? 0xFF9AD7FF : accent; }
    int shadow() { return this == BLUE ? 0xFF000000 : mix(background, text, .03f); }
    int navDepth() { return this == BLUE ? 0xFF0F1D2D : raisedDepth(); }
    int navMarker() { return accent; }
    int navGlow() { return this == BLUE ? 0x384DAFFF : (navMarker() & 0xFFFFFF) | 0x38000000; }
    int chartGrid() { return mix(background, border, .55f); }

    int win() { return 0xFF70DCA0; }
    int winText() { return win(); }
    int loss() { return 0xFFDB8993; }
    int warning() { return loss(); }
    int winGlow() { return 0xFF70DCA0; }
    int lossGlow() { return 0xFFFF697D; }
    int winBar() { return 0xFF409D72; }
    int lossBar() { return 0xFFAE5464; }
    int winSurface() { return 0xFF20553F; }
    int lossSurface() { return 0xFF70313D; }
    int winChipText() { return 0xFFB5F5D0; }
    int lossChipText() { return 0xFFFFC0C8; }
    int safeTile() { return 0xFF173B32; }
    int mineTile() { return 0xFF48252E; }
    int explodedTile() { return 0xFF69333E; }
    int safeGlow() { return 0xFF71E6AF; }

    int risk(int grade) { return DARK_RISK[grade]; }
    int spectrum(int index) { return DARK_SPECTRUM[index]; }

    private static final int[] DARK_RISK = {0xFFFF697D, 0xFFFFA45F, 0xFFFFDB69, 0xFF80D7AA, 0xFF5FE2CC};
    private static final int[] DARK_SPECTRUM = {0xFFFF5547, 0xFFFF992F, 0xFFFFE24C, 0xFFAEF354};

    private static int opaque(int color) { return 0xFF000000 | color; }

    static int mix(int from, int to, float t) {
        int color = 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = from >> shift & 255, b = to >> shift & 255;
            color |= Math.round(a + (b - a) * t) << shift;
        }
        return color;
    }
}

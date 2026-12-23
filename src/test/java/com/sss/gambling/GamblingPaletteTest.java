package com.sss.gambling;

final class GamblingPaletteTest {
    static void verify() {
        if (!java.util.Arrays.equals(GamblingPalette.values(), new GamblingPalette[]{
                GamblingPalette.BLUE, GamblingPalette.GRAY, GamblingPalette.PURPLE, GamblingPalette.GREEN}))
            throw new AssertionError("Unexpected theme set or order");
        for (GamblingPalette theme : GamblingPalette.values()) {
            for (int surface : new int[]{theme.background, theme.sidebar(), theme.panel, theme.raised(),
                    theme.disabled(), theme.input, theme.tooltip()}) {
                readable(theme, theme.text, surface, "main text");
                readable(theme, theme.secondaryText(), surface, "secondary text");
            }
            readable(theme, theme.accent, theme.balanceSurface(), "EMC balance");
            int glow = GamblingPalette.mix(theme.background, theme.accent, theme.balanceGlowOpacity(false) / 255f);
            readable(theme, theme.balanceLabel(), glow, "EMC label over glow");
            readable(theme, theme.winChipText(), theme.winSurface(), "win badge");
            readable(theme, theme.lossChipText(), theme.lossSurface(), "loss badge");
            readable(theme, theme.winText(), theme.background, "win result");
            readable(theme, theme.loss(), theme.background, "loss result");
            // Blue keeps its original primary button ink and surface.
            if (theme != GamblingPalette.BLUE) readable(theme, theme.primaryText(), theme.primary(), "primary button");
        }
        System.out.println("Verified readability of four GUI palettes");
    }

    private static void readable(GamblingPalette theme, int ink, int surface, String label) {
        contrast(theme, ink, surface, label, 4.5);
    }

    private static void contrast(GamblingPalette theme, int ink, int surface, String label, double minimum) {
        double a = luminance(ink), b = luminance(surface);
        double ratio = (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
        if (ratio < minimum) throw new AssertionError(theme + " " + label + ": " + ratio);
    }

    private static double luminance(int color) {
        return .2126 * channel(color >>> 16) + .7152 * channel(color >>> 8) + .0722 * channel(color);
    }

    private static double channel(int value) {
        double srgb = (value & 255) / 255.0;
        return srgb <= .04045 ? srgb / 12.92 : Math.pow((srgb + .055) / 1.055, 2.4);
    }

    private GamblingPaletteTest() {}
}

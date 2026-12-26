package com.sss.gambling;

public final class GamblingPaletteTest {
    public static void main(String[] args){verify();}
    static void verify() {
        if (!java.util.Arrays.equals(GamblingPalette.values(), new GamblingPalette[]{
                GamblingPalette.BLUE, GamblingPalette.GRAY, GamblingPalette.PURPLE, GamblingPalette.GREEN, GamblingPalette.NETHERITE}))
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
        verifyNetherite();
        System.out.println("Verified readability of five GUI palettes and the exclusive warmer Netherite theme");
    }

    private static int[] colors(GamblingPalette p){
        return new int[]{p.background,p.panel,p.card,p.active,p.accent,p.text,p.secondary,p.border,p.input,p.hover};
    }
    private static float hue(int color){
        return java.awt.Color.RGBtoHSB((color>>16)&255,(color>>8)&255,color&255,null)[0]*360f;
    }
    private static void verifyNetherite(){
        int[][] controls={
                {0x0B1420,0x142536,0x24384B,0x225C96,0x63B5FF,0xE1EDFF,0x91A9C1,0x24384B,0x0B1420,0x324F66},
                {0x151719,0x202326,0x34383D,0x555D66,0xB7C0CC,0xE8EBEF,0xA0A7AF,0x42474D,0x1A1D20,0x454B52},
                {0x171222,0x231B33,0x3B2D50,0x6946A0,0xBB98F5,0xEDE4FA,0xAE9DBF,0x4B3A61,0x1C1529,0x4D3B68},
                {0x0E1B17,0x172B24,0x254538,0x347B59,0x7BD9AA,0xDCEFE5,0x91B5A4,0x315344,0x12231C,0x305A46}
        };
        for(int p=0;p<controls.length;p++){
            int[] actual=colors(GamblingPalette.values()[p]);
            for(int i=0;i<actual.length;i++)if((actual[i]&0xffffff)!=controls[p][i])
                throw new AssertionError("Unrelated theme changed: "+p+"/"+i);
        }
        var warm=GamblingPalette.NETHERITE;
        int[] old={0x09070D,0x151020,0x271A39,0x57357A,0xD2A9FF,0xF0E7FA,0xB4A3C8,0x44325A,0x110B19,0x3D2855};
        int[] expected={0x0A070D,0x191020,0x2E1B38,0x633673,0xDEA8F5,0xF2E7F7,0xBAA2C7,0x4D3258,0x140B19,0x462851};
        int[] actual=colors(warm);
        for(int i=0;i<actual.length;i++){
            if((actual[i]&0xffffff)!=expected[i])throw new AssertionError("Netherite color "+i);
            float shift=hue(actual[i])-hue(old[i]);
            if(shift<7||shift>17||hue(actual[i])>=300||Math.abs(luminance(actual[i])-luminance(old[i]))>.015)
                throw new AssertionError("Excessive hue/brightness shift of "+i+": "+shift);
        }
        if(luminance(warm.background)>.005||warm.winText()!=0xFF70DCA0||warm.loss()!=0xFFDB8993
                ||warm.winSurface()!=0xFF20553F||warm.lossSurface()!=0xFF70313D
                ||warm.winGlow()!=0xFF70DCA0||warm.lossGlow()!=0xFFFF697D)
            throw new AssertionError("Netherite must stay nearly black and preserve semantics");
        for(int surface:new int[]{warm.panel,warm.card,warm.hover,warm.background}){
            readable(warm,warm.winText(),surface,"gain");
            readable(warm,warm.loss(),surface,"loss");
            readable(warm,warm.accent,surface,"themed highlight");
        }
        // Verify the exact shared paint that Choose Apps and the other laptop screens consume.
        var style=com.sss.cryptoeconomy.client.EconomyStyle.Theme.NETHERITE;
        var ui=com.sss.cryptoeconomy.client.EconomyStyle.paint(style).palette();
        if(ui.window()!=warm.background||ui.panel()!=warm.panel||ui.button()!=warm.card||
                ui.accent()!=warm.accent||ui.positive()!=warm.winText()||ui.negative()!=warm.loss()||
                ui!=com.sss.cryptoeconomy.client.EconomyStyle.palette(style))
            throw new AssertionError("Rendered shared UI must use the exact same palette");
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

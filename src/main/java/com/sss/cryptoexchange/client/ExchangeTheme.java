package com.sss.cryptoexchange.client;

import com.sss.cryptoeconomy.client.EconomyStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class ExchangeTheme {
    record Area(int x, int y, int width, int height) {
        int right() { return x + width; }
        int bottom() { return y + height; }
        boolean contains(double px, double py) { return px >= x && py >= y && px < right() && py < bottom(); }
        Area inset(int pad) { return new Area(x + pad, y + pad, width - pad * 2, height - pad * 2); }
    }

    static final int WINDOW = 0xff101124;
    static final int PANEL = 0xff14172b;
    static final int CHART = 0xff0d1122;
    static final int LINE = 0xff393355;
    static final int VIOLET = 0xffa46aff;
    static final int TEXT = 0xffe7f2ff;
    static final int MUTED = 0xff9fb6ce;
    static final int BLUE = 0xff49a9ff;
    static final int GREEN = 0xff45d9a3;
    static final int RED = 0xffff617d;
    static final int ORANGE = 0xffffad64;

    // Retain the exchange's semantic tokens; resolve them against Gambling's live palette at draw time.
    static int themed(int color) {
        EconomyStyle.Palette palette = EconomyStyle.theme();
        int rgb = switch (color | 0xff000000) {
            case WINDOW -> palette.window();
            case PANEL -> palette.panel();
            case CHART, 0xff050917, 0xff050816 -> palette.inset();
            case TEXT -> palette.text();
            case MUTED -> palette.muted();
            case VIOLET, BLUE -> palette.accent();
            case GREEN -> palette.positive();
            case RED -> palette.negative();
            case LINE, 0xff494060, 0xff50436a -> palette.border();
            case 0xff1b233b, 0xff232944 -> blend(palette.inset(), palette.border(), .56);
            case 0xff657595 -> blend(palette.border(), palette.muted(), .65);
            case 0xff20243b, 0xff26223a, 0xff20223b, 0xff20253e, 0xff1b2339,
                 0xff1d233b, 0xff1b223a, 0xff242840 -> palette.button();
            case 0xff37304f, 0xff36305d, 0xff2c2850, 0xff2d2950, 0xff283052,
                 0xff38315a, 0xff282d4d, 0xff483474 -> palette.selected();
            case 0xff181c2a -> palette.disabled();
            case 0xff171b31, 0xff131c34, 0xff171d33, 0xff181f33 ->
                    blend(palette.panel(), palette.button(), .36);
            default -> color;
        };
        return (rgb & 0x00ffffff) | (color & 0xff000000);
    }

    private static final double[][] CUTS = new double[9][];

    static {
        for (int radius = 1; radius < CUTS.length; radius++) {
            double[] cuts = new double[radius];
            for (int row = 0; row < radius; row++) {
                double dy = radius - row - .5;
                cuts[row] = radius - Math.sqrt(radius * radius - dy * dy);
            }
            CUTS[radius] = cuts;
        }
    }

    private ExchangeTheme() {}

    static void pixelFrame(GuiGraphicsExtractor graphics, Area box, int frame, int face) {
        if (box.width() <= 0 || box.height() <= 0) return;
        EconomyStyle.panel(graphics, box.x(), box.y(), box.width(), box.height(), themed(face), themed(frame));
    }

    static void surface(GuiGraphicsExtractor graphics, Area area, int color) {
        pixelFrame(graphics, area, LINE, color);
    }

    /** Wallet and Shop History cell backgrounds use the native physical-pixel AA feather. */
    static void roundedCell(GuiGraphicsExtractor graphics,Area box,int radius,int color){
        if(box.width()<=0||box.height()<=0)return;
        if(com.sss.cryptoeconomy.client.UiEditBridge.observing())
            com.sss.cryptoeconomy.client.UiEditBridge.paintBox(graphics,"panel",box.x(),box.y(),box.width(),box.height(),
                    ()->drawRoundedCell(graphics,box,radius,color));
        else drawRoundedCell(graphics,box,radius,color);
    }

    private static void drawRoundedCell(GuiGraphicsExtractor graphics,Area box,int radius,int color){
        int r=Math.max(0,Math.min(radius,Math.min(box.width(),box.height())/2));
        int ink=themed(color);
        if(r==0){graphics.fill(box.x(),box.y(),box.right(),box.bottom(),ink);return;}
        com.sss.gambling.GamblingTheme.economyRoundedCell(graphics,box.x(),box.y(),box.width(),box.height(),r,ink);
    }

    static void rounded(GuiGraphicsExtractor graphics, Area box, int radius, int color) {
        if(com.sss.cryptoeconomy.client.UiEditBridge.observing())com.sss.cryptoeconomy.client.UiEditBridge.paintBox(graphics,"panel",box.x(),box.y(),box.width(),box.height(),()->drawLayoutRounded(graphics,box,radius,color));else drawLayoutRounded(graphics,box,radius,color);
















    }

    private static void scan(GuiGraphicsExtractor graphics, Area box, int cut, int y, int color, int opacity) {
        graphics.fill(box.x() + cut, y, box.right() - cut, y + 1, color);
        if (opacity > 0 && cut > 0) {
            int edge = tint(color, opacity);
            graphics.fill(box.x() + cut - 1, y, box.x() + cut, y + 1, edge);
            graphics.fill(box.right() - cut, y, box.right() - cut + 1, y + 1, edge);
        }
    }

    static int tint(int color, int alpha) {
        return themed(color) & 0xFFFFFF | alpha << 24;
    }

    static int mix(int from, int to, double weight) {
        return blend(themed(from), themed(to), weight);
    }

    private static int blend(int from, int to, double weight) {
        int red = (int) ((from >> 16 & 255) * (1 - weight) + (to >> 16 & 255) * weight);
        int green = (int) ((from >> 8 & 255) * (1 - weight) + (to >> 8 & 255) * weight);
        int blue = (int) ((from & 255) * (1 - weight) + (to & 255) * weight);
        return 0xff000000 | red << 16 | green << 8 | blue;
    }

    private static void drawLayoutRounded(GuiGraphicsExtractor graphics,Area box,int radius,int color) {
        color = themed(color);
        if (box.width() <= 0 || box.height() <= 0) return;
        int r = Math.min(radius, Math.min(box.width(), box.height()) / 2);
        if (r == 0) {
            graphics.fill(box.x(), box.y(), box.right(), box.bottom(), color);
            return;
        }
        graphics.fill(box.x(), box.y() + r, box.right(), box.bottom() - r, color);
        for (int row = 0; row < r; row++) {
            double edge = CUTS[r][row];
            int cut = (int) Math.ceil(edge);
            int opacity = (int) ((color >>> 24) * (cut - edge));
            scan(graphics, box, cut, box.y() + row, color, opacity);
            scan(graphics, box, cut, box.bottom() - row - 1, color, opacity);
        }
    
            }
}

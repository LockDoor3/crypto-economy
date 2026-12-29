package com.sss.gambling;

import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Text primitives shared by the gambling screen and its extracted views. */
final class GamblingScreenText {
    private GamblingScreenText() {}

    static void glowingText(GuiGraphicsExtractor g, Font font, String label, int x, int y, float size, int width,
                             int ink, int glow, float strength) {
        int measured = Math.max(1, font.width(label));
        float scale = Math.min(size, (float) width / measured);
        g.pose().pushMatrix();
        try {
            g.pose().translate((float)(x),(float)(y));
            int glowColor = GamblingMesh.alpha(glow, (int) (strength * 28));
            for (int i = 0; i < 8; i++) {
                double angle = i * Math.PI / 4;
                g.pose().pushMatrix();
                g.pose().translate((float)(1.05 * Math.cos(angle)),(float)(1.05 * Math.sin(angle)));
                g.pose().scale((float)(scale),(float)(scale));
                com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, label, -measured / 2, 0, glowColor, false);
                g.pose().popMatrix();
            }
            g.pose().scale((float)(scale),(float)(scale));
            com.sss.cryptoeconomy.client.UiEditBridge.drawString(g,font, label, -measured / 2, 0, ink, false);
        } finally {
            g.pose().popMatrix();
        }
    }

    static void centered(GuiGraphicsExtractor g, Font font, String text, int x, int y, float maxScale, int maxWidth, int color) {
        int measured = Math.max(1, font.width(text));
        float scale = Math.min(maxScale, (float) maxWidth / measured);
        g.pose().pushMatrix();
        g.pose().translate((float)(x),(float)(y));
        g.pose().scale((float)(scale),(float)(scale));
        GamblingTheme.drawText(g, font, text, -measured / 2, 0, color);
        g.pose().popMatrix();
    }

    static void draw(GuiGraphicsExtractor g, Font font, String text, int x, int y, int color, int max) {
        GamblingTheme.drawText(g, font, truncate(font, text, max), x, y, color);
    }

    static String truncate(Font font, String text, int max) {
        return font.width(text) <= max ? text : font.plainSubstrByWidth(text, Math.max(0, max - 7)) + "…";
    }

    static Component t(String key, Object... values) {
        return Component.translatable("gambling." + key, values);
    }

    static String percent(double n) { return String.format(Locale.US, "%.2f%%", n * 100); }

    static String multiple(int at) { return String.format(Locale.ROOT, "%.2f×", at / 100.0); }
}

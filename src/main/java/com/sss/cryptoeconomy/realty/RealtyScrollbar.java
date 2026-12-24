package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.client.EconomyStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Shop-style inset track with a thumb inside the rail; screens own their scroll offset and input. */
final class RealtyScrollbar {
    static final int WIDTH = 7;

    private RealtyScrollbar() {}

    static void draw(GuiGraphicsExtractor g, EconomyStyle.Palette p, int x, int y, int height,
                     int thumbY, int thumbHeight, boolean active) {
        if (height <= 0) return;
        EconomyStyle.panel(g, x, y, WIDTH, height, p.inset(), p.border());
        int h = Math.min(height, thumbHeight);
        if (h <= 0) return;
        int top = Math.max(y, Math.min(y + height - h, thumbY));
        EconomyStyle.panel(g, x + 1, top, WIDTH - 2, h, active ? p.accent() : p.muted(), 0);
    }
}

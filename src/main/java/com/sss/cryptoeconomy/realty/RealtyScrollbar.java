package com.sss.cryptoeconomy.realty;

import com.sss.cryptoeconomy.client.EconomyStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Shop-style inset track with a thumb inside the rail; screens own their scroll offset and input. */
final class RealtyScrollbar {
    static final int WIDTH = com.sss.cryptoeconomy.client.EconomyScrollbar.WIDTH;

    private RealtyScrollbar() {}

    static void draw(GuiGraphicsExtractor g, EconomyStyle.Palette p, int x, int y, int height,
                     int thumbY, int thumbHeight, boolean active) {
        com.sss.cryptoeconomy.client.EconomyScrollbar.draw(g,p,x,y,WIDTH,height,thumbY,thumbHeight,active);
    }
}

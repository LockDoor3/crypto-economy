package com.sss.gambling;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Reuses EditBox clipping, cursor and selection positions while drawing into the current GUI pose. */
final class GamblingInputGraphics extends GuiGraphics {
    private final GuiGraphics target;
    private final GamblingPalette theme;
    private final boolean empty;

    GamblingInputGraphics(GuiGraphics target, GamblingPalette theme, boolean empty) {
        super(Minecraft.getInstance(), target.bufferSource());
        this.target = target;
        this.theme = theme;
        this.empty = empty;
    }

    @Override public int drawString(Font font, String text, int x, int y, int color, boolean shadow) {
        return target.drawString(font, text, x, y, empty ? theme.secondaryText() : color, false);
    }

    @Override public int drawString(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
        return target.drawString(font, text, x, y, empty ? theme.secondaryText() : color, false);
    }

    @Override public int drawString(Font font, Component text, int x, int y, int color, boolean shadow) {
        return target.drawString(font, text, x, y, empty ? theme.secondaryText() : color, false);
    }

    @Override public void fill(RenderType type, int x, int y, int right, int bottom, int color) {
        if (type == RenderType.guiTextHighlight()) {
            target.fill(RenderType.guiOverlay(), x, y, right, bottom, GamblingMesh.alpha(theme.accent, 48));
        } else {
            target.fill(type, x, y, right, bottom, type == RenderType.guiOverlay() ? theme.text : color);
        }
    }
}

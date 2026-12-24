package com.sss.gambling;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import static com.sss.gambling.GamblingTheme.mix;
import static com.sss.gambling.GamblingTheme.palette;

/** A quiet shared surface behind the roulette wheel and its bet choices. */
final class RouletteBackdrop {
    private static final float ROUNDING = 9;
    private static final int GRID_INSET = 10;
    private static final int MIN_SPACING = 10;
    private static final float DOT_SIZE = .82f;

    private RouletteBackdrop() {}

    static void draw(GuiGraphicsExtractor g, int x, int y, int width, int height) {
        if (width <= 2 || height <= 2) return;

        var p = palette();
        boolean light = p.flat();
        int edge = light ? mix(p.border, p.accent, .08f) : mix(p.border, p.inset(), .22f);
        int top = light ? mix(p.panel, p.inset(), .32f) : mix(p.panel, p.accent, .045f);
        int bottom = light ? mix(p.inset(), p.panel, .22f) : mix(p.inset(), p.panel, .18f);
        GamblingShapes.rect(g, x, y, width, height, ROUNDING, edge);
        GamblingShapes.gradient(g, x + 1, y + 1, width - 2, height - 2, ROUNDING - 1, top, bottom, false);

        if (width < GRID_INSET * 2 || height < GRID_INSET * 2) return;
        // Anchor the centered pattern within the rounded corners, and cap work on very large GUIs.
        int spacing = Math.max(MIN_SPACING, Math.max((width + 31) / 32, (height + 25) / 26));
        int columns = 1 + (width - GRID_INSET * 2) / spacing;
        int rows = 1 + (height - GRID_INSET * 2) / spacing;
        float firstX = x + (width - (columns - 1) * spacing - DOT_SIZE) * .5f;
        float firstY = y + (height - (rows - 1) * spacing - DOT_SIZE) * .5f;
        int tint = light ? p.accent : mix(p.border, p.accent, .4f);
        int dot = GamblingMesh.alpha(tint, light ? 30 : 63);
        GamblingMesh.draw(g, mesh -> {
            for (int row = 0; row < rows; row++) {
                float dy = firstY + row * spacing;
                for (int col = 0; col < columns; col++) {
                    float dx = firstX + col * spacing;
                    mesh.quad(new GamblingMesh.Point(dx, dy), dot,
                            new GamblingMesh.Point(dx + DOT_SIZE, dy), dot,
                            new GamblingMesh.Point(dx + DOT_SIZE, dy + DOT_SIZE), dot,
                            new GamblingMesh.Point(dx, dy + DOT_SIZE), dot);
                }
            }
        });
    }
}

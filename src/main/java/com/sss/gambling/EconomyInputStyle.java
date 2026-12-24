package com.sss.gambling;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The native Gambling input frame and palette for all laptop applications. */
public final class EconomyInputStyle {
    private EconomyInputStyle() {}

    public static void frame(GuiGraphicsExtractor g, int x, int y, int width, int height,
                             boolean focused, boolean editable, boolean invalid) {
        var p = GamblingTheme.palette();
        GamblingShapes.outline(g, x, y, width, height, GamblingShapes.INPUT,
                invalid ? p.loss() : focused && editable ? p.accent : p.inputBorder(),
                editable ? p.input : GamblingTheme.mix(p.input, p.disabled(), .35f));
    }

    public static int textColor() { return GamblingTheme.palette().text; }
    public static int hintColor() { return GamblingTheme.palette().secondaryText(); }
    public static int errorColor() { return GamblingTheme.palette().loss(); }
    public static int selectionColor() { return GamblingMesh.alpha(GamblingTheme.palette().accent, 48); }

    /** Preserves the active GUI transform, vanilla cursor positions and selection. */
    public static GuiGraphicsExtractor textGraphics(GuiGraphicsExtractor g, boolean empty) {
        return new GamblingInputGraphics(g, GamblingTheme.palette(), empty);
    }
}

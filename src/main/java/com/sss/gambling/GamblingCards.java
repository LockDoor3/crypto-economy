package com.sss.gambling;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import static com.sss.gambling.GamblingTheme.*;

final class GamblingCards {
    private static final float CORNER = 8;
    private static final int[] GAMES = {0xff469cdb, 0xffca647d, 0xffba8550, 0xff43a484, 0xff8a70ce, 0xff4294a5, 0xffc28bd9, PlinkoView.CORAL};

    record Box(int x, int y, int w, int h) {
        int center() { return x + w / 2; }
        boolean contains(double mx, double my) { return mx >= x && mx < x + w && my >= y && my < y + h; }
    }

    static Box cell(Box grid, int columns, int rows, int gap, int index) {
        int col = index % columns, row = index / columns;
        int availableWidth = grid.w() - (columns - 1) * gap;
        int availableHeight = grid.h() - (rows - 1) * gap;
        int left = availableWidth * col / columns, top = availableHeight * row / rows;
        return new Box(grid.x() + left + col * gap, grid.y() + top + row * gap,
                availableWidth * (col + 1) / columns - left, availableHeight * (row + 1) / rows - top);
    }

    /** Divide after subtracting the internal gaps; the first and last cells hit the exact frame edges. */
    static Box rowCell(int x, int y, int width, int height, int count, int gap, int column) {
        return cell(new Box(x, y, width, height), count, 1, gap, column);
    }

    static Box modalClose(Box modal) {
        return new Box(modal.x() + modal.w() - 24, modal.y() + 5, 19, 18);
    }

    static void closeButton(GuiGraphics g,Box box,boolean enabled,float hover,float pressed){
        int ink=economyPanelButton(g,box.x(),box.y(),box.w(),box.h(),enabled,false,hover,pressed,0);
        int depth=com.sss.cryptoeconomy.client.EconomyStyle.buttonDepth(box.w(),box.h());
        closeGlyph(g,box.x(),box.y(),box.w(),box.h(),depth,economyButtonOffset(box.w(),box.h(),enabled,pressed),ink);
    }

    /** Immediate-mode dialogs use the same panel button painter as the rest of the economy UI. */
    static void modalButton(GuiGraphics g, Font font, Box box, Component label, boolean enabled, boolean primary,
                            int mx, int my, boolean close) {
        boolean hover = enabled && box.contains(mx, my);
        if(close){closeButton(g,box,enabled,hover?1:0,0);return;}
        boolean down = hover && org.lwjgl.glfw.GLFW.glfwGetMouseButton(
                net.minecraft.client.Minecraft.getInstance().getWindow().getWindow(),
                org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        int ink = economyPanelButton(g, box.x(), box.y(), box.w(), box.h(), enabled, primary,
                hover ? 1 : 0, down ? 1 : 0, 0);
        int depth = com.sss.cryptoeconomy.client.EconomyStyle.buttonDepth(box.w(), box.h());
        float offset = economyButtonOffset(box.w(), box.h(), enabled, down ? 1 : 0);
        text(g, font, label, box.center(), box.y() + (box.h() - depth - 8) / 2 + Math.round(offset),
                box.w() - 6, 1, ink);
    }

    static Box homeCell(Box grid, int count, int index) {
        int columns = count >= 7 ? 4 : count >= 5 ? 3 : count;
        int rows = count >= 5 ? 2 : 1;
        Box start = cell(grid, columns, rows, 11, index);
        if ((count != 5 && count != 7) || index != count - 1) return start;
        Box end = cell(grid, columns, rows, 11, index + 1);
        return new Box(start.x(), start.y(), end.x() + end.w() - start.x(), start.h());
    }

    static void homeFrame(GuiGraphics g, Box box, int color, float hover, float press) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"panel",box.x(),box.y(),box.w(),box.h())) {
        var p = palette();
        if (p.flat()) {
            int fill = mix(p.panel, p.hover, .32f * hover + .26f * press);
            int edge = mix(p.border, color, .13f + .18f * hover);
            GamblingShapes.rect(g, box.x(), box.y() + 1, box.w(), box.h() - 1, CORNER, p.raisedDepth());
            GamblingShapes.outline(g, box.x(), box.y() + press, box.w(), box.h() - 1, CORNER, edge, fill);
            return;
        }
        int fill = mix(p.card, color, (p.flat() ? .17f : .13f) + hover * .10f);
        int depth = p.flat() ? 1 : 3;
        GamblingShapes.rect(g, box.x(), box.y() + depth, box.w(), box.h() - depth, CORNER,
                mix(p.raisedDepth(), color, p.flat() ? .10f : .15f));
        GamblingShapes.outline(g, box.x(), box.y() + (p.flat() ? 1 : 2) * press, box.w(),
                box.h() - depth, CORNER, p.border, fill);
    
        }}

    static int gameColor(int game) { return GAMES[game - GamblingNetwork.CRASH]; }

    static int textAccent(int color) {
        var p = palette();
        return mix(color, p.text, p.flat() ? .58f : .45f);
    }

    static void frame(GuiGraphics g, Box box, int color, float hover, float press, boolean featured, long now, int seed) {
        if (box.w() < 4 || box.h() < 4) return;
        var p = palette();
        int fill = p.flat() ? mix(mix(p.panel, p.hover, .34f * hover + .22f * press), color,
                (featured ? .095f : .043f) + .04f * hover)
                : mix(mix(p.card, p.hover, hover * .58f), color,
                (featured ? .20f : .09f) + .07f * hover + .10f * press);
        int edge = mix(p.border, color, p.flat() ? (featured ? .39f : .25f) + hover * .21f
                : (featured ? .58f : .37f) + hover * .28f);
        float radius = Math.min(CORNER, Math.min(box.w(), box.h()) / 2f - 1);
        var quality = GamblingConfig.CASES_QUALITY.get();
        if (quality != GamblingConfig.CasesQuality.LOW) {
            float strength = (featured ? .62f : .28f) + .68f * hover;
            GamblingShapes.softGlow(g, box.x(), box.y(), box.w(), box.h(), radius, color,
                    2.8f, quality == GamblingConfig.CasesQuality.HIGH ? 3 : 2, strength * (p.flat() ? .37f : 1));
        }
        GamblingShapes.outline(g, box.x(), box.y(), box.w(), box.h(), radius, edge, fill);
        if (quality != GamblingConfig.CasesQuality.LOW) {
            long cycle = featured ? 3700 : 5100;
            double phase = Math.floorMod(now + seed * 613L, cycle) / (double) cycle;
            sweep(g, box, radius, phase, textAccent(color), hover, quality == GamblingConfig.CasesQuality.HIGH ? 16 : 12, p.flat() ? .74f : 1);
        }
    }

    static void sweep(GuiGraphics g, Box box, float radius, double phase, int color, float hover, int segments, float opacity) {
        double arc = .20;
        int power = (int) ((94 + 72 * hover) * opacity);
        GamblingMesh.draw(g, mesh -> {
            for (int i = 0; i < segments; i++) {
                double a = i / (double) segments, b = (i + 1) / (double) segments;
                double from = phase + arc * (a - .5), to = phase + arc * (b - .5);
                int ca = GamblingMesh.alpha(color, (int) (power * Math.sin(Math.PI * a)));
                int cb = GamblingMesh.alpha(color, (int) (power * Math.sin(Math.PI * b)));
                mesh.quad(rimPoint(box, radius, .25, from), ca, rimPoint(box, radius, .25, to), cb,
                        rimPoint(box, radius, 1.55, to), GamblingMesh.alpha(color, 0),
                        rimPoint(box, radius, 1.55, from), GamblingMesh.alpha(color, 0));
            }
        });
    }

    private static GamblingMesh.Point rimPoint(Box box, double radius, double inset, double phase) {
        double radiusInset = Math.max(.25, radius - inset);
        double horizontal = box.w() - 2 * radius, vertical = box.h() - 2 * radius;
        double corner = radiusInset * Math.PI / 2;
        double distance = (phase - Math.floor(phase)) * (2 * horizontal + 2 * vertical + 4 * corner);
        for (int side = 0; side < 4; side++) {
            double length = side % 2 == 0 ? horizontal : vertical;
            double fromX = box.x() + (side == 1 || side == 2 ? box.w() - radius : radius);
            double fromY = box.y() + (side >= 2 ? box.h() - radius : radius);
            double angle = (side - 1) * Math.PI / 2;
            if (distance <= length) {
                return new GamblingMesh.Point(fromX + radiusInset * Math.cos(angle) - distance * Math.sin(angle),
                        fromY + radiusInset * Math.sin(angle) + distance * Math.cos(angle));
            }
            distance -= length;
            if (distance <= corner || side == 3) {
                double curve = angle + Math.min(corner, distance) / radiusInset;
                return new GamblingMesh.Point(fromX - length * Math.sin(angle) + radiusInset * Math.cos(curve),
                        fromY + length * Math.cos(angle) + radiusInset * Math.sin(curve));
            }
            distance -= corner;
        }
        throw new AssertionError();
    }

    static void text(GuiGraphics g, Font font, Component title, int center, int y, int room, float scale, int ink) {
        scale = Math.min(scale, Math.max(1, room) / (float) Math.max(1, font.width(title)));
        g.pose().pushPose();
        try {
            g.pose().translate(center, y, 0);
            g.pose().scale(scale, scale, 1);
            drawCentered(g, font, title, 0, 0, ink);
        } finally {
            g.pose().popPose();
        }
    }

    static void buttonFace(GuiGraphics g, Font font, Box box, Component title, int color, boolean enabled, float hover) {
        buttonFace(g,font,box,title,color,enabled,hover,false,0);
    }

    static void closeFace(GuiGraphics g, Font font, Box box, int color, boolean enabled, float hover) {
        buttonFace(g,font,box,Component.empty(),color,enabled,hover,true,0);
    }

    static void navigationFace(GuiGraphics g,Font font,Box box,Component title,int color,boolean enabled,float hover,float press){
        buttonFace(g,font,box,title,color,enabled,hover,false,press);
    }

    private static void buttonFace(GuiGraphics g, Font font, Box box, Component title, int color, boolean enabled, float hover,boolean close,float press) {
        try(var layoutPreview = com.sss.cryptoeconomy.client.UiEditBridge.box(g,"widget",box.x(),box.y(),box.w(),box.h())) {
        var p = palette();
        if (p.flat()) {
            int fill = enabled ? mix(mix(p.raised(), p.hover, .51f * hover), color, .08f + .10f * hover) : p.disabled();
            int edge = enabled ? mix(p.border, color, .22f + .30f * hover) : p.border;
            int depth = Math.min(1, box.h() / 4);
            GamblingShapes.rect(g, box.x(), box.y() + depth, box.w(), box.h() - depth, 5, p.raisedDepth());
            GamblingShapes.outline(g, box.x(), box.y()+press*depth, box.w(), box.h() - depth, 5, edge, fill);
            int ink=enabled?p.text:p.secondaryText();
            if(close)closeGlyph(g,box.x(),box.y(),box.w(),box.h(),depth,0,ink);
            else text(g, font, title, box.center(), box.y() + Math.max(1, (box.h() - depth - 8) / 2)+Math.round(press*depth),
                    box.w() - 6, .95f, ink);
            return;
        }
        int fill = enabled ? mix(p.raised(), color, .18f + hover * .12f) : p.disabled();
        int depth = Math.min(3, box.h() / 4);
        GamblingShapes.raised(g, box.x(), box.y(), box.w(), box.h(), 5, depth, press*(depth-.5f),
                enabled ? p.navDepth() : p.raisedDepth(), fill, mix(fill, color, enabled ? .22f : .08f));
        int ink=enabled?p.text:p.secondaryText();
        if(close)closeGlyph(g,box.x(),box.y(),box.w(),box.h(),depth,0,ink);
        else text(g, font, title, box.center(), box.y() + Math.max(1, (box.h() - depth - 8) / 2)+Math.round(press*depth),
                box.w() - 6, .95f, ink);
    
        }}

    private GamblingCards() {}
}

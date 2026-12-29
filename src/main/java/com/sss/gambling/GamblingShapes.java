package com.sss.gambling;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

final class GamblingShapes {
    static final float WINDOW = 14, PANEL = 9, BUTTON = 6, INPUT = 5.5f;
    private static final int CORNER_SEGMENTS = 8;
    private static final int POINTS = 4 * (CORNER_SEGMENTS + 1);
    private static final float[] NORMAL_X = new float[POINTS];
    private static final float[] NORMAL_Y = new float[POINTS];

    static {
        for (int i = 0; i < POINTS; i++) {
            int corner = i / (CORNER_SEGMENTS + 1);
            double angle = (corner - 1 + (i % (CORNER_SEGMENTS + 1)) / (double) CORNER_SEGMENTS) * Math.PI / 2;
            NORMAL_X[i] = (float) Math.cos(angle);
            NORMAL_Y[i] = (float) Math.sin(angle);
        }
    }

    static void rect(GuiGraphics g, float x, float y, float w, float h, float radius, int color) {
        gradient(g, x, y, w, h, radius, color, color, false);
    }

    /** Same scale-aware AA mesh, but a list cell does not force a separate GUI flush. */
    static void cell(GuiGraphics g,float x,float y,float w,float h,float radius,int color){
        emit(g,x,y,w,h,radius,color,color,false);
    }

    static void gradient(GuiGraphics g, float x, float y, float w, float h, float radius,
                         int from, int to, boolean horizontal) {
        emit(g, x, y, w, h, radius, from, to, horizontal);
        g.flush();
    }

    private static void emit(GuiGraphics g, float x, float y, float w, float h, float radius,
                             int from, int to, boolean horizontal) {
        if (w <= 0 || h <= 0 || (from >>> 24 | to >>> 24) == 0) return;
        var bufferSource = g.bufferSource();
        var buffer = bufferSource.getBuffer(RenderType.gui());
        Matrix4f pose = g.pose().last().pose();
        float scale = (float) (Minecraft.getInstance().getWindow().getGuiScale() * Math.abs(pose.m00()));
        float feather = 1.2f / Math.max(1, scale);
        float r = Math.min(radius, Math.min(w, h) / 2);
        float currentRadius = Math.max(0, r - feather * 0.5f);
        float outerRadius = r + feather * 0.5f;
        float mx = x + w / 2, my = y + h / 2;
        int centerColor = rgba(from, to, 0.5f);
        for (int i = 0; i < POINTS; i++) {
            int j = (i + 1) % POINTS;
            float ax = cornerX(x, w, r, i), ay = cornerY(y, h, r, i);
            float bx = cornerX(x, w, r, j), by = cornerY(y, h, r, j);
            float aX = ax + NORMAL_X[i] * currentRadius, aY = ay + NORMAL_Y[i] * currentRadius;
            float bX = bx + NORMAL_X[j] * currentRadius, bY = by + NORMAL_Y[j] * currentRadius;
            int a = rgba(from, to, horizontal ? (aX - x) / w : (aY - y) / h);
            int b = rgba(from, to, horizontal ? (bX - x) / w : (bY - y) / h);
            vertex(buffer, pose, mx, my, centerColor);
            vertex(buffer, pose, bX, bY, b);
            vertex(buffer, pose, aX, aY, a);
            vertex(buffer, pose, aX, aY, a);
            vertex(buffer, pose, ax + NORMAL_X[i] * outerRadius, ay + NORMAL_Y[i] * outerRadius, a & 0xFFFFFF);
            vertex(buffer, pose, aX, aY, a);
            vertex(buffer, pose, bX, bY, b);
            vertex(buffer, pose, bx + NORMAL_X[j] * outerRadius, by + NORMAL_Y[j] * outerRadius, b & 0xFFFFFF);
        }
    }

    static void raised(GuiGraphics g, int x, int y, int w, int h, float radius,
                       float depth, float pressed, int base, int surface, int highlight) {
        emit(g, x, y + depth, w, h - depth, radius, base, base, false);
        emit(g, x, y + pressed, w, h - depth, radius, highlight, surface, false);
        g.flush();
    }

    static void outline(GuiGraphics g, float x, float y, float w, float h, float radius, int edge, int fill) {
        emit(g, x, y, w, h, radius, edge, edge, false);
        emit(g, x + 1, y + 1, w - 2, h - 2, Math.max(1, radius - 1), fill, fill, false);
        g.flush();
    }

    static void glow(GuiGraphics g, float x, float y, float w, float h, float radius, int color, float strength) {
        if (strength <= 0) return;
        for (int i = 5; i >= 1; i--) {
            int ink = GamblingMesh.alpha(color, Math.round(strength * (7 + (5 - i) * 5)));
            emit(g, x - i, y - i, w + 2 * i, h + 2 * i, radius + i, ink, ink, false);
        }
        g.flush();
    }

    static void softGlow(GuiGraphics g, float x, float y, float w, float h, float radius, int color,
                         float reach, int layers, float strength) {
        var buffer = g.bufferSource().getBuffer(RenderType.gui());
        var pose = g.pose().last().pose();
        int maxOpacity = Math.round(Math.min(150, 37 * strength));
        float inner = radius;
        int innerInk = GamblingMesh.alpha(color, maxOpacity);
        for (int layer = 1; layer <= layers; layer++) {
            float t = layer / (float) layers;
            float outer = radius + reach * t;
            int outerInk = GamblingMesh.alpha(color, Math.round(maxOpacity * (1 - t) * (1 - t)));
            for (int i = 0; i < POINTS; i++) {
                int j = (i + 1) % POINTS;
                float ax = cornerX(x, w, radius, i), ay = cornerY(y, h, radius, i);
                float bx = cornerX(x, w, radius, j), by = cornerY(y, h, radius, j);
                vertex(buffer, pose, ax + NORMAL_X[i] * inner, ay + NORMAL_Y[i] * inner, innerInk);
                vertex(buffer, pose, bx + NORMAL_X[j] * inner, by + NORMAL_Y[j] * inner, innerInk);
                vertex(buffer, pose, bx + NORMAL_X[j] * outer, by + NORMAL_Y[j] * outer, outerInk);
                vertex(buffer, pose, ax + NORMAL_X[i] * outer, ay + NORMAL_Y[i] * outer, outerInk);
            }
            inner = outer;
            innerInk = outerInk;
        }
        g.flush();
    }

    private static float cornerX(float x, float w, float radius, int i) {
        int corner = i / (CORNER_SEGMENTS + 1);
        return x + (corner < 2 ? w - radius : radius);
    }

    private static float cornerY(float y, float h, float radius, int i) {
        int corner = i / (CORNER_SEGMENTS + 1);
        return y + (corner == 0 || corner == 3 ? radius : h - radius);
    }

    private static int rgba(int a, int b, float fraction) {
        if (a == b) return a;
        float t = Math.max(0, Math.min(1, fraction));
        return GamblingMesh.alpha(GamblingTheme.mix(a, b, t), Math.round((a >>> 24) * (1 - t) + (b >>> 24) * t));
    }

    private static void vertex(VertexConsumer buffer, Matrix4f pose, float x, float y, int color) {
        buffer.vertex(pose, x, y, 0).color(color >> 16 & 255, color >> 8 & 255, color & 255, color >>> 24).endVertex();
    }

    private GamblingShapes() {}
}


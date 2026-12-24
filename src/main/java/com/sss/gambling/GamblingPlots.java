package com.sss.gambling;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import java.util.function.DoubleToIntFunction;

import static com.sss.gambling.GamblingMesh.*;
import static com.sss.gambling.GamblingTheme.*;

final class GamblingPlots {
    static final int DIAL_MARKS = 32;
    private static final int SPECTRUM_STOPS = 4;
    private static final double[] STROKE_RADII = {0, 1.65, 2.2, 2.7, 3.4, 4.3, 5.4, 6.8, 8.5};

    static void dial(GuiGraphicsExtractor g, double x, double y, double r, double chance, double pointer, int flash, float glow) {
        var theme = palette();
        double inner = r * 0.82;
        double start = 0.5 - chance / 2;
        var matrix = g.pose();
        double pixelsPerUnit = Minecraft.getInstance().getWindow().getGuiScale() * Math.hypot(matrix.m00(), matrix.m01());
        double feather = GamblingVisualLayout.dialFeather(pixelsPerUnit);
        int segments = GamblingVisualLayout.dialSegments((r + 4.35) * pixelsPerUnit);
        DoubleToIntFunction active = phase -> spectrum(theme, phase);
        GamblingMesh.draw(g, mesh -> {
            mesh.arc(x, y, 0, inner, 0, 1, 0, segments, phase -> theme.dialFace());
            wheelBand(mesh, x, y, inner, r, start, chance, feather, segments, theme.card, active);
            wheelBand(mesh, x, y, r + 3.1, r + 4.35, start, chance, feather, segments, theme.dialEdge(), active);
            if (glow > 0) {
                double edge = r + 3.725;
                int transparent = alpha(flash, 0), hot = alpha(flash, (int) (175 * glow));
                for (int i = 0; i < segments; i++) {
                    double from = i / (double) segments, to = (i + 1) / (double) segments;
                    mesh.radialQuad(x, y, edge - 7, edge, from, to, transparent, transparent, hot, hot);
                    mesh.radialQuad(x, y, edge, edge + 8, from, to, hot, hot, transparent, transparent);
                }
                mesh.arc(x, y, r + 3.1, r + 4.35, 0, 1, feather, segments, phase -> alpha(flash, (int) (255 * glow)));
            }
            for (int i = 0; i < DIAL_MARKS; i++) {
                double turn = i / (double) DIAL_MARKS;
                double length = i % 8 == 0 ? 2.2 : 1.05;
                double spread = i % 8 == 0 ? 0.0016 : 0.001;
                int ink = theme.dialTick(i % 8 == 0);
                mesh.radialQuad(x, y, inner - 2 - length, inner - 2, turn - spread, turn + spread,
                        ink, ink, ink, ink);
            }
            Point tip = polar(x, y, r - 1, pointer);
            Point tail = polar(x, y, r + 6.2, pointer);
            double angle = pointer * Math.PI * 2;
            double sx = Math.cos(angle) * 2.8, sy = Math.sin(angle) * 2.8;
            var left = new Point(tail.x() - sx, tail.y() - sy);
            var right = new Point(tail.x() + sx, tail.y() + sy);
            mesh.arc(tip.x(), tip.y(), 0, 1.9, 0, 1, 3.2, 28, phase -> alpha(theme.accent, 95));
            mesh.smoothTriangle(tip,left,right,theme.text,1/Math.max(1,pixelsPerUnit));
        });
    }

    private static void wheelBand(GamblingMesh mesh, double x, double y, double inner, double outer,
                                  double start, double chance, double feather, int segments,
                                  int inactive, DoubleToIntFunction active) {
        mesh.arc(x, y, inner, outer, start, chance, feather, segments, active);
        mesh.arc(x, y, inner, outer, start + chance, 1 - chance, feather, segments, phase -> inactive);
    }

    static void balanceHalo(GuiGraphicsExtractor g, double x, double y, int labelWidth, int color, int opacity, boolean low) {
        double left = x - labelWidth / 2.0 + 2, right = x + labelWidth / 2.0 - 2;
        double radius = 7.5;
        int segments = low ? 8 : 14;
        int bands = 4;
        GamblingMesh.draw(g, mesh -> {
            int inner = alpha(color, opacity);
            for (int band = 0; band < bands; band++) {
                double t = (band + 1.0) / bands;
                double from = radius * band / bands, to = radius * t;
                int outer = alpha(color, (int) Math.round(opacity * (1 - t * t * (3 - 2 * t))));
                for (int side : new int[]{-1, 1}) {
                    mesh.quad(new Point(left, y + side * from), inner, new Point(right, y + side * from), inner,
                            new Point(right, y + side * to), outer, new Point(left, y + side * to), outer);
                }
                for (int i = 0; i < segments; i++) {
                    double a = i / (2.0 * segments), b = (i + 1) / (2.0 * segments);
                    mesh.radialQuad(right, y, from, to, a, b, inner, inner, outer, outer);
                    mesh.radialQuad(left, y, from, to, .5 + a, .5 + b, inner, inner, outer, outer);
                }
                inner = outer;
            }
        });
    }

    static double curveY(double baseline, double height, double ceiling, double position) {
        return baseline - height * (Math.pow(ceiling, position) - 1) / (ceiling - 1);
    }

    static void curve(GuiGraphicsExtractor g, double x, double baseline, double width, double height,
                      double ceiling, double end, int color, int flash, float glow, double cashout, int neutral) {
        if (width <= 0 || height <= 0) return;
        int segments = Math.max(1, (int) Math.ceil(width * end));
        double log = Math.log(ceiling);
        double tipX = x + width * end, tipY = curveY(baseline, height, ceiling, end);
        float tipBlend = continuation(end, cashout, width);
        int tipColor = mix(color, neutral, tipBlend);
        int fillAlpha = palette().flat() ? 146 : 115;
        GamblingMesh.draw(g, mesh -> {
            var previous = new CurvePoint(x, baseline, -height * log / ((ceiling - 1) * width));
            int previousColor = color;
            for (int i = 1; i <= segments && end > 0; i++) {
                double fraction = end * i / segments;
                var next = new CurvePoint(x + width * fraction, curveY(baseline, height, ceiling, fraction),
                        -height * log * Math.pow(ceiling, fraction) / ((ceiling - 1) * width));
                int nextColor = mix(color, neutral, continuation(fraction, cashout, width));
                mesh.quad(previous.offset(0), alpha(previousColor, 115),
                        new Point(previous.x(), baseline), alpha(previousColor, 0),
                        new Point(next.x(), baseline), alpha(nextColor, 0), next.offset(0), alpha(nextColor, 115));
                previous = next;
                previousColor = nextColor;
            }
            var start = new CurvePoint(x, baseline, -height * log / ((ceiling - 1) * width));
            previous = start;
            int[] inks = strokeColors(color, flash, glow);
            int[] postInks = strokeColors(neutral, neutral, 0);
            float previousBlend = 0;
            for (int i = 1; i <= segments && end > 0; i++) {
                double fraction = end * i / segments;
                var next = new CurvePoint(x + width * fraction, curveY(baseline, height, ceiling, fraction),
                        -height * log * Math.pow(ceiling, fraction) / ((ceiling - 1) * width));
                float nextBlend = continuation(fraction, cashout, width);
                for (int ring = 1; ring < STROKE_RADII.length; ring++) {
                    double inner = STROKE_RADII[ring - 1], outer = STROKE_RADII[ring];
                    int near = blendStroke(inks[ring - 1], postInks[ring - 1], previousBlend);
                    int far = blendStroke(inks[ring], postInks[ring], previousBlend);
                    int nextNear = blendStroke(inks[ring - 1], postInks[ring - 1], nextBlend);
                    int nextFar = blendStroke(inks[ring], postInks[ring], nextBlend);
                    mesh.quad(previous.offset(inner), near, next.offset(inner), nextNear,
                            next.offset(outer), nextFar, previous.offset(outer), far);
                    mesh.quad(previous.offset(-inner), near, next.offset(-inner), nextNear,
                            next.offset(-outer), nextFar, previous.offset(-outer), far);
                }
                previous = next;
                previousBlend = nextBlend;
            }
            if (end > 0) {
                cap(mesh, start, false, inks);
                for (int i = 0; i < inks.length; i++) postInks[i] = blendStroke(inks[i], postInks[i], tipBlend);
                cap(mesh, previous, true, postInks);
            }
            mesh.arc(tipX, tipY, 0, 3.05, 0, 1, 4.2, phase -> alpha(tipColor, 108));
            mesh.arc(tipX, tipY, 0, 2.5, 0, 1, 0.6, phase -> mix(palette().text, tipColor, 0.2f));
            if (cashout >= 0 && cashout <= end) {
                double cx = x + width * cashout, cy = curveY(baseline, height, ceiling, cashout);
                mesh.arc(cx, cy, 0, 3.35, 0, 1, .55, phase -> palette().background);
                mesh.arc(cx, cy, 0, 2.35, 0, 1, .45, phase -> palette().win());
            }
        });
    }

    private static float continuation(double position, double cashout, double width) {
        return cashout < 0 ? 0 : (float) Math.max(0, Math.min(1, (position - cashout) * width / 7));
    }

    private static int blendStroke(int from, int to, float blend) {
        if (blend == 0) return from;
        if (blend == 1) return to;
        return alpha(mix(from, to, blend), Math.round((from >>> 24) * (1 - blend) + (to >>> 24) * blend));
    }

    private static int[] strokeColors(int color, int flash, float glow) {
        int[] inks = new int[STROKE_RADII.length];
        inks[0] = color;
        inks[1] = color;
        int aura = mix(color, flash, glow * .8f);
        for (int i = 2; i < inks.length; i++) {
            double distance = (STROKE_RADII[i] - 1.65) / (STROKE_RADII[inks.length - 1] - 1.65);
            int opacity = (int) ((48 + 61 * glow) * Math.pow(1 - distance, 2.6));
            inks[i] = alpha(aura, opacity);
        }
        return inks;
    }

    private static void cap(GamblingMesh mesh, CurvePoint end, boolean forward, int[] inks) {
        double tangent = Math.atan2(1, -end.slope()) / (2 * Math.PI);
        double start = tangent + (forward ? -.25 : .25);
        for (int i = 1; i < STROKE_RADII.length; i++) {
            for (int j = 0; j < 24; j++) {
                double a = start + j / 48.0, b = start + (j + 1) / 48.0;
                mesh.radialQuad(end.x(), end.y(), STROKE_RADII[i - 1], STROKE_RADII[i], a, b,
                        inks[i - 1], inks[i - 1], inks[i], inks[i]);
            }
        }
    }

    static void roulettePointers(GuiGraphicsExtractor g, double x, double topTip, double bottomTip) {
        GamblingMesh.draw(g, mesh -> {
            pointer(mesh, x, topTip, -1);
            pointer(mesh, x, bottomTip, 1);
        });
    }

    private static void pointer(GamblingMesh mesh, double x, double tipY, int outward) {
        int light = palette().pointer(), clear = alpha(light, 0);
        double baseY = tipY + outward * 5.5;
        mesh.arc(x, baseY, 0, 1.7, 0, 1, 2.3, phase -> alpha(light, 56));
        var tip = new Point(x, tipY);
        var left = new Point(x - 4.1, baseY);
        var right = new Point(x + 4.1, baseY);
        var leftEdge = new Point(x - 5, baseY + outward * .8);
        var rightEdge = new Point(x + 5, baseY + outward * .8);
        var pointEdge = new Point(x, tipY - outward);
        mesh.triangle(left, right, tip, light);
        mesh.quad(left, light, tip, light, pointEdge, clear, leftEdge, clear);
        mesh.quad(tip, light, right, light, rightEdge, clear, pointEdge, clear);
        mesh.quad(right, light, left, light, leftEdge, clear, rightEdge, clear);
    }

    private static int spectrum(GamblingPalette theme, double phase) {
        double stop = phase * (SPECTRUM_STOPS - 1);
        int segment = Math.min(SPECTRUM_STOPS - 2, (int) stop);
        return mix(theme.spectrum(segment), theme.spectrum(segment + 1), (float) (stop - segment));
    }

    private record CurvePoint(double x, double y, double slope) {
        Point offset(double distance) {
            double normal = distance / Math.sqrt(1 + slope * slope);
            return new Point(x - slope * normal, y + normal);
        }
    }

    private GamblingPlots() {}
}




package com.sss.gambling;

/** Feathered procedural details for the wheel, batched into its existing mesh. */
final class RouletteWheelEffects {
    private static final double TAU = 2 * Math.PI;
    private static final int GLOW_SIDES = 24;
    private static final double[] GLOW_X = new double[GLOW_SIDES + 1];
    private static final double[] GLOW_Y = new double[GLOW_SIDES + 1];
    private static final double[] GLOW_RADII = {0, .39, .70, 1};
    private static final double[] GLOW_OPACITY = {.61, .38, .14, 0};
    private static final double[] POCKET_RADII = {0, .10, .24, .42, .59, .72, .84, 1};
    private static final double[] POCKET_RADIAL_ALPHA = {0, .34, .78, 1, .62, .13, .02, 0};
    private static final double[] POCKET_SIDE_ALPHA = {0, .35, .72, .93, 1, .93, .72, .35, 0};

    static {
        for (int i = 0; i < GLOW_SIDES; i++) {
            double angle = TAU * i / GLOW_SIDES;
            GLOW_X[i] = Math.cos(angle);
            GLOW_Y[i] = Math.sin(angle);
        }
        GLOW_X[GLOW_SIDES] = GLOW_X[0];
        GLOW_Y[GLOW_SIDES] = GLOW_Y[0];
    }

    private RouletteWheelEffects() {}

    /**
     * Draw one wheel pocket. Angles are turns, and pixel is one physical pixel
     * expressed in local GUI units. Both boundary ramps point into the pocket,
     * so its original shape, angular span, and dividers do not grow.
     */
    static void sector(GamblingMesh mesh, double cx, double cy, double inner, double outer,
                       double start, double span, int inside, int outside, double pixel) {
        if (inner < 0 || !(outer > inner) || !(span > 0) || !Double.isFinite(span)) return;
        double feather = .92 * physicalPixel(pixel);
        double outerAA = angularFeather(outer, span, feather);
        double innerAA = inner > 0 ? angularFeather(inner, span, feather) : outerAA;
        double end = start + span;
        int clearInside = GamblingMesh.alpha(inside, 0), clearOutside = GamblingMesh.alpha(outside, 0);

        // Independent angles give the inner and outer rims the same physical feather width.
        GamblingMesh.Point ia = GamblingMesh.polar(cx, cy, inner, start);
        GamblingMesh.Point oa = GamblingMesh.polar(cx, cy, outer, start);
        double innerStart = start + innerAA, outerStart = start + outerAA;
        double innerEnd = end - innerAA, outerEnd = end - outerAA;
        GamblingMesh.Point innerA = GamblingMesh.polar(cx, cy, inner, innerStart);
        GamblingMesh.Point outerA = GamblingMesh.polar(cx, cy, outer, outerStart);
        mesh.quad(ia, clearInside, innerA, inside, outerA, outside, oa, clearOutside);

        int subdivisions = Math.max(1, Math.min(256, (int) Math.ceil(span * 256)));
        for (int i = 1; i <= subdivisions; i++) {
            double fraction = (double) i / subdivisions;
            GamblingMesh.Point innerB = GamblingMesh.polar(cx, cy, inner,
                    i == subdivisions ? innerEnd : innerStart + (innerEnd - innerStart) * fraction);
            GamblingMesh.Point outerB = GamblingMesh.polar(cx, cy, outer,
                    i == subdivisions ? outerEnd : outerStart + (outerEnd - outerStart) * fraction);
            mesh.quad(innerA, inside, innerB, inside, outerB, outside, outerA, outside);
            innerA = innerB;
            outerA = outerB;
        }

        mesh.quad(innerA, inside, GamblingMesh.polar(cx, cy, inner, end), clearInside,
                GamblingMesh.polar(cx, cy, outer, end), clearOutside, outerA, outside);
    }

    /** Four fixed, recessed ticks in the outer housing, away from the top pointer. */
    static void bezelMarks(GamblingMesh mesh, double cx, double cy, double radius, int color, double pixel) {
        double physical = physicalPixel(pixel);
        double inner = radius * .938, outer = Math.min(radius * .977, inner + 3.4);
        double circumference = TAU * (inner + outer) * .5;
        double halfWidth = .78 * physical / circumference;
        double ramp = .37 * physical / circumference;
        for (int i = 0; i < 4; i++) {
            double turn = .125 + i * .25;
            angleBand(mesh, cx, cy, inner, outer, turn - halfWidth, turn + halfWidth, ramp, color);
        }
    }

    /** One inset color wash, with no overlapping strokes at the corners or over the number. */
    static void pocketGlow(GamblingMesh mesh, double cx, double cy, double inner, double outer,
                           double start, double span, int color, double pixel) {
        int opacity = color >>> 24;
        if (opacity == 0 || !(inner > 0) || !(outer > inner) || !(span > 0) || !Double.isFinite(span)) return;
        double physical = physicalPixel(pixel);
        double inset = Math.min(.85 * physical, (outer - inner) * .14);
        double firstRadius = inner + inset, depth = outer - inset - firstRadius;
        int columns = POCKET_SIDE_ALPHA.length;
        var previous = new GamblingMesh.Point[columns];
        var current = new GamblingMesh.Point[columns];
        pocketRow(previous, cx, cy, firstRadius, start, span, physical);
        int[] previousColors = new int[columns], currentColors = new int[columns];
        java.util.Arrays.fill(previousColors, GamblingMesh.alpha(color, 0));

        // The soft center sits inside the pocket; the light falls off before the white label.
        for (int row = 1; row < POCKET_RADII.length; row++) {
            pocketRow(current, cx, cy, firstRadius + depth * POCKET_RADII[row], start, span, physical);
            for (int col = 0; col < columns; col++)
                currentColors[col] = GamblingMesh.alpha(color,
                        (int) Math.round(opacity * POCKET_RADIAL_ALPHA[row] * POCKET_SIDE_ALPHA[col]));
            for (int col = 0; col < columns - 1; col++)
                mesh.quad(previous[col], previousColors[col], previous[col + 1], previousColors[col + 1],
                        current[col + 1], currentColors[col + 1], current[col], currentColors[col]);
            var points = previous;
            previous = current;
            current = points;
            var colors = previousColors;
            previousColors = currentColors;
            currentColors = colors;
        }
    }

    private static void pocketRow(GamblingMesh.Point[] row, double cx, double cy, double radius,
                                  double start, double span, double pixel) {
        double margin = Math.min(.12 * span, .65 * pixel / (TAU * radius));
        double width = span - 2 * margin;
        for (int col = 0; col < row.length; col++)
            row[col] = GamblingMesh.polar(cx, cy, radius, start + margin + width * col / (row.length - 1));
    }

    private static void angleBand(GamblingMesh mesh, double cx, double cy, double inner, double outer,
                                  double start, double end, double ramp, int color) {
        int transparent = GamblingMesh.alpha(color, 0);
        mesh.radialQuad(cx, cy, inner, outer, start, start + ramp, transparent, color, color, transparent);
        mesh.radialQuad(cx, cy, inner, outer, start + ramp, end - ramp, color, color, color, color);
        mesh.radialQuad(cx, cy, inner, outer, end - ramp, end, color, transparent, transparent, color);
    }

    /** Short, soft ARGB outcome halo behind the fixed pointer; width is its half-width. */
    static void pointerGlow(GamblingMesh mesh, double x, double wheelTop, double width, int color, double pixel) {
        int opacity = color >>> 24;
        if (opacity == 0 || !(width > 0) || !Double.isFinite(width)) return;
        double physical = physicalPixel(pixel);
        double y = wheelTop - 2.7;
        double radiusX = width * 2.15 + .35 * physical;
        double radiusY = 3.35 + width * .50 + .45 * physical;
        GamblingMesh.Point center = new GamblingMesh.Point(x, y);
        for (int band = 0; band < GLOW_RADII.length - 1; band++) {
            double from = GLOW_RADII[band], to = GLOW_RADII[band + 1];
            int inner = GamblingMesh.alpha(color, (int) Math.round(opacity * GLOW_OPACITY[band]));
            int outer = GamblingMesh.alpha(color, (int) Math.round(opacity * GLOW_OPACITY[band + 1]));
            if ((inner >>> 24 | outer >>> 24) == 0) continue;
            GamblingMesh.Point inA = from == 0 ? center : haloPoint(x, y, radiusX, radiusY, from, 0);
            GamblingMesh.Point outA = haloPoint(x, y, radiusX, radiusY, to, 0);
            for (int i = 1; i <= GLOW_SIDES; i++) {
                GamblingMesh.Point inB = from == 0 ? center : haloPoint(x, y, radiusX, radiusY, from, i);
                GamblingMesh.Point outB = haloPoint(x, y, radiusX, radiusY, to, i);
                mesh.quad(inA, inner, inB, inner, outB, outer, outA, outer);
                inA = inB;
                outA = outB;
            }
        }
    }

    private static GamblingMesh.Point haloPoint(double x, double y, double radiusX, double radiusY,
                                                 double ratio, int point) {
        return new GamblingMesh.Point(x + radiusX * ratio * GLOW_X[point],
                y + radiusY * ratio * GLOW_Y[point]);
    }

    private static double angularFeather(double radius, double span, double width) {
        // Limit extreme scales so that the two feather strips always leave an opaque center.
        return Math.min(span * .22, Math.asin(Math.min(1, width / radius)) / TAU);
    }

    private static double physicalPixel(double pixel) {
        return pixel > 0 && Double.isFinite(pixel) ? pixel : 1;
    }
}

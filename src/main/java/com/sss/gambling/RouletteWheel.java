package com.sss.gambling;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A client-only European wheel. The server still supplies the winning number. */
final class RouletteWheel {
    private static final int[] CLOCKWISE = {
        0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10,
        5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26
    };
    private static final double STEP = 1.0 / CLOCKWISE.length;
    private static final double SECTOR_DEGREES = 360.0 / CLOCKWISE.length;
    private static final int[] SLOT_BY_NUMBER = indexByNumber();
    private static final String[] LABELS = labels();

    private RouletteWheel() {}

    private static int[] indexByNumber() {
        int[] slots = new int[CLOCKWISE.length];
        for (int i = 0; i < CLOCKWISE.length; i++) slots[CLOCKWISE[i]] = i;
        return slots;
    }

    private static String[] labels() {
        String[] result = new String[CLOCKWISE.length];
        for (int i = 0; i < CLOCKWISE.length; i++) result[i] = Integer.toString(CLOCKWISE[i]);
        return result;
    }

    /** Degrees clockwise from the fixed 12 o'clock pointer with the wheel at rest. */
    static double sectorAngle(int number) {
        if (number < 0 || number >= SLOT_BY_NUMBER.length) throw new IllegalArgumentException("Invalid wheel number");
        return SLOT_BY_NUMBER[number] * SECTOR_DEGREES;
    }

    /** Wheel rotation in [0, 360) that puts this number's center under the pointer. */
    static double landingRotation(int number) {
        return normalize(-sectorAngle(number));
    }

    /** Stable visual stop within the winning sector; the round ID does not affect the outcome. */
    static double landingRotation(int number, java.util.UUID roundId) {
        double center = landingRotation(number);
        if (roundId == null) return center;
        int sample = (int) (roundId.getLeastSignificantBits() & 1023L);
        // Keep clear of the divider even on the smallest wheel: .35 of a sector vs .5 at its edge.
        double offset = (sample / 1023.0 * 2.0 - 1.0) * .35 * SECTOR_DEGREES;
        return normalize(center + offset);
    }

    /** Glyph angle in screen space; the top is upright and the bottom is upside down. */
    static double labelRotation(int number, double rotationDegrees) {
        return normalize(sectorAngle(number) + normalize(rotationDegrees));
    }

    static int numberAtPointer(double rotationDegrees) {
        int slot = (int) Math.floor(normalize(-rotationDegrees) / SECTOR_DEGREES + .5);
        return CLOCKWISE[slot % CLOCKWISE.length];
    }

    static boolean isRed(int number) {
        return GamblingRules.rouletteIsRed(number);
    }

    private static double normalize(double degrees) {
        if (!Double.isFinite(degrees)) return 0;
        double wrapped = degrees % 360.0;
        // Suppress negative zero when the sector is 0 or the wheel makes a whole turn.
        return wrapped < 0 ? wrapped + 360.0 : wrapped + 0.0;
    }

    /** Outer wheel diameter in GUI pixels; reserve up to six more pixels above for the pointer. */
    static void render(GuiGraphicsExtractor g, Font font, int centerX, int centerY, int diameter, double rotationDegrees, int pointerGlow) {
        render(g, font, centerX, centerY, diameter, rotationDegrees, pointerGlow, -1);
    }

    /** landedNumber is the revealed result; use -1 while spinning or if no result is visible. */
    static void render(GuiGraphicsExtractor g, Font font, int centerX, int centerY, int diameter, double rotationDegrees,
                       int pointerGlow, int landedNumber) {
        if (diameter < 20) return;
        var theme = GamblingTheme.palette();
        double radius = diameter * .5;
        double turn = normalize(rotationDegrees) / 360.0;
        double inner = radius * .434;
        double outer = radius * .889;
        double originalLabelRadius = radius * .707;
        double labels = radius * .781;
        var pose = g.pose();
        double guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        double pixel = 1.0 / Math.max(1.0, guiScale * Math.hypot(pose.m00(), pose.m01()));
        double feather = .9 * pixel;
        double halfGap = Math.min(STEP * .075, .38 / (2 * Math.PI * radius));
        double span = STEP - 2 * halfGap;
        int landedSlot = landedNumber >= 0 && landedNumber < SLOT_BY_NUMBER.length ? SLOT_BY_NUMBER[landedNumber] : -1;
        int frame = mix(0xff171925, theme.border, .57f);
        int bevel = mix(0xff282735, theme.accent, .20f);
        int rim = mix(0xff252430, theme.secondary, .25f);
        int dark = mix(0xff292630, theme.border, .28f);
        int red = mix(0xff713b4c, theme.loss(), .15f);
        int zero = mix(0xff2e6856, theme.win(), .18f);
        int recess = mix(0xff11131c, theme.shadow(), .38f);
        int hub = mix(0xff20212c, theme.border, .33f);
        int dividers = recess;
        int hubLine = recess;
        int shadow = 0x58090610;
        int bezelMark = GamblingMesh.alpha(mix(rim, theme.secondary, .52f), 154);

        GamblingMesh.draw(g, mesh -> {
            mesh.arc(centerX, centerY + 1.2, 0, radius - .2, 0, 1, .6, t -> shadow);
            mesh.arc(centerX, centerY, 0, radius - .35, 0, 1, feather, t -> frame);
            mesh.arc(centerX, centerY, radius * .923, radius - .4, 0, 1, feather,
                    t -> mix(frame, rim, .20f + (float)(.63 * light(t))));
            mesh.arc(centerX, centerY, outer, radius * .927, 0, 1, feather,
                    t -> mix(recess, bevel, .20f + (float)(.72 * light(t))));
            mesh.arc(centerX, centerY, 0, outer, 0, 1, 0, t -> dividers);

            // The dividers show through a narrow, uniform gap between equal sectors.
            // Six radial quads per sector keep the circumference smooth in one triangle batch.
            for (int i = 0; i < CLOCKWISE.length; i++) {
                int number = CLOCKWISE[i];
                int tone = number == 0 ? zero : isRed(number) ? red : dark;
                int inside = mix(tone, 0xff141320, .29f);
                int outside = mix(tone, 0xffefe6fb, number != 0 && !isRed(number) ? .075f : .105f);
                double start = pocketStart(turn, i, halfGap);
                RouletteWheelEffects.sector(mesh, centerX, centerY, inner, outer, start, span,
                        inside, outside, pixel);
            }

            // Cover the rotating outer polygon edge with a thin stationary continuation of the bevel.
            mesh.arc(centerX, centerY, outer - .65 * pixel, outer + .2 * pixel, 0, 1, .35 * pixel,
                    t -> mix(recess, bevel, .20f + (float)(.72 * light(t))));
            mesh.arc(centerX, centerY, inner * .86, inner, 0, 1, feather,
                    t -> mix(recess, bevel, .10f + (float)(.70 * light(t))));
            // A uniform disk avoids the triangular gradients where the fan meets at the center.
            mesh.arc(centerX, centerY, 0, inner * .88, 0, 1, feather, t -> hub);
            mesh.arc(centerX, centerY, inner * .69, inner * .725, 0, 1, feather, t -> hubLine);

            RouletteWheelEffects.bezelMarks(mesh, centerX, centerY, radius, bezelMark, pixel);
            if (landedSlot >= 0) {
                // The glow follows the pocket, including off-center stops, not the fixed pointer.
                RouletteWheelEffects.pocketGlow(mesh, centerX, centerY, inner, outer,
                        pocketStart(turn, landedSlot, halfGap), span, pocketGlowColor(landedNumber), pixel);
            }

            // The only pointer is fixed at 12 o'clock; it is outside the transform of the sectors.
            double y = centerY - radius;
            double width = Math.max(3, Math.min(5.4, radius * .087));
            RouletteWheelEffects.pointerGlow(mesh, centerX, y, width, pointerGlow, pixel);
            int neutralPointer = mix(0xfffaf4ff, 0xffcbb6ee, .28f);
            float pointerTint = .32f * ((pointerGlow >>> 24) / 255f);
            int pointerFace = pointerTint == 0 ? neutralPointer
                    : mix(neutralPointer, GamblingMesh.alpha(pointerGlow, 255), pointerTint);
            mesh.smoothTriangle(new GamblingMesh.Point(centerX - width - .8, y - 6),
                    new GamblingMesh.Point(centerX + width + .8, y - 6),
                    new GamblingMesh.Point(centerX, y + 6.4), 0xff15131f,pixel);
            mesh.smoothTriangle(new GamblingMesh.Point(centerX - width, y - 5),
                    new GamblingMesh.Point(centerX + width, y - 5),
                    new GamblingMesh.Point(centerX, y + 5),
                    pointerFace,pixel);
        });

        // The text anchor and tangent come from the same world angle as the spinning pocket.
        double pitch = 2 * originalLabelRadius * Math.sin(Math.PI * STEP);
        int maxWidth = 1;
        for (String label : LABELS) maxWidth = Math.max(maxWidth, font.width(label));
        float scale = (float) Math.min(.95, Math.max(.18, (pitch - .75) / (maxWidth + .5)));
        for (int i = 0; i < CLOCKWISE.length; i++) {
            String label = LABELS[i];
            double angle = labelRotation(CLOCKWISE[i], rotationDegrees);
            var point = GamblingMesh.polar(centerX, centerY, labels, angle / 360.0);
            int color = CLOCKWISE[i] == 0 ? 0xffe6fff3 : 0xfff9f4fc;
            g.pose().pushMatrix();
            try {
                g.pose().translate((float)(point.x()),(float)(point.y()));
                g.pose().rotate((float)Math.toRadians((float) angle));
                g.pose().scale((float)(scale),(float)(scale));
                g.pose().translate((float)(-font.width(label) * .5),(float)(-font.lineHeight * .42));
                g.text(font,label,0,0,com.sss.cryptoeconomy.client.GuiInput.legacyTextColor(color),false);
            } finally {
                g.pose().popMatrix();
            }
        }
    }

    private static double pocketStart(double turn, int slot, double halfGap) {
        return turn + slot * STEP - STEP * .5 + halfGap;
    }

    private static int pocketGlowColor(int number) {
        if (number == 0) return 0x5076c4a0;
        if (isRed(number)) return 0x62e58c9e;
        return 0x609e9cbb;
    }

    static float pointerGlowStrength(long now, long shownAt, long hiddenAt) {
        long revealSample = hiddenAt == 0 ? now : Math.min(now, hiddenAt);
        float revealed = shownAt == 0 ? 1f : pointerGlowProgress(revealSample - shownAt);
        return hiddenAt == 0 ? revealed : revealed * (1f - pointerGlowProgress(now - hiddenAt));
    }

    static float pointerGlowProgress(long ageMs) {
        float t = Math.max(0, Math.min(1, ageMs / 250f));
        return t * t * (3 - 2 * t);
    }

    private static double light(double turn) {
        return (.5 + .5 * Math.cos((turn + .125) * 2 * Math.PI));
    }

    private static int mix(int from, int to, float weight) {
        return GamblingPalette.mix(from, to, weight);
    }
}

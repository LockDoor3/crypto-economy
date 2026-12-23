package com.sss.gambling;

/** Geometry only: no Minecraft client startup and no server or wager calls. */
public final class RouletteWheelTest {
    private static final int[] EXPECTED = {
        0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10,
        5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26
    };
    private static final double STEP = 360.0 / EXPECTED.length;

    public static void main(String[] args) {
        verify();
    }

    private static void verifyLandingVariation() {
        for (int number : EXPECTED) {
            double center = RouletteWheel.landingRotation(number);
            if (RouletteWheel.landingRotation(number, null) != center)
                throw new AssertionError("Idle wheel no longer uses sector center");
            double min = 0, max = 0;
            for (int sample = 0; sample < 1024; sample++) {
                var id = new java.util.UUID(0, sample);
                double stop = RouletteWheel.landingRotation(number, id);
                double offset = Math.IEEEremainder(stop - center, 360.0);
                if (stop != RouletteWheel.landingRotation(number, id)
                        || RouletteWheel.numberAtPointer(stop) != number
                        || RouletteWheel.numberAtPointer(stop + 720.0) != number
                        || Math.abs(offset) > .35 * STEP + 1e-10)
                    throw new AssertionError("Unstable or out-of-sector stop: " + number + " / " + sample);
                min = Math.min(min, offset);
                max = Math.max(max, offset);
            }
            if (min >= -.34 * STEP || max <= .34 * STEP)
                throw new AssertionError("The stop does not vary to both sides of sector " + number);
        }
    }

    static void verify() {
        verifyLandingVariation();
        check(RouletteWheel.pointerGlowProgress(-1) == 0 && RouletteWheel.pointerGlowProgress(0) == 0,
                "No result glow before or at the reveal frame");
        check(RouletteWheel.pointerGlowProgress(125) == .5f && RouletteWheel.pointerGlowProgress(250) == 1
                && RouletteWheel.pointerGlowProgress(300) == 1, "Smooth pointer glow reaches full strength in 250 ms");
        for (int age = 1; age <= 250; age++)
            check(RouletteWheel.pointerGlowProgress(age) > RouletteWheel.pointerGlowProgress(age - 1),
                    "Pointer glow increases throughout the reveal");
        check(RouletteWheel.pointerGlowStrength(1000, 100, 1000) == 1
                && RouletteWheel.pointerGlowStrength(1125, 100, 1000) == .5f
                && RouletteWheel.pointerGlowStrength(1250, 100, 1000) == 0,
                "Previous outcome glow fades out over 250 ms on the next spin");
        check(RouletteWheel.pointerGlowStrength(225, 100, 225) == .5f
                && RouletteWheel.pointerGlowStrength(350, 100, 225) == .25f,
                "Starting again during fade-in doesn't brighten the glow");
        boolean[] seen = new boolean[EXPECTED.length];
        for (int slot = 0; slot < EXPECTED.length; slot++) {
            int number = EXPECTED[slot];
            check(!seen[number], "number repeated: " + number);
            seen[number] = true;
            check(Math.abs(RouletteWheel.sectorAngle(number) - slot * STEP) < 1e-10,
                    "clockwise order at " + slot);
            double landing = RouletteWheel.landingRotation(number);
            check(landing >= 0 && landing < 360.0, "wrapped landing with " + number);
            check(nearAngle(RouletteWheel.labelRotation(number, landing), 0.0), "upright at pointer " + number);
            for (int quarter = 0; quarter < 4; quarter++) {
                double offset = quarter * 90.0;
                check(nearAngle(RouletteWheel.labelRotation(number, landing + offset), offset),
                        "glyph follows the pocket in quarter " + quarter + " for " + number);
            }
            for (int turns = -5; turns <= 5; turns++) {
                double revolutions = 360.0 * turns;
                check(RouletteWheel.numberAtPointer(landing + revolutions) == number, "landing " + number);
                check(RouletteWheel.numberAtPointer(landing + revolutions + STEP * .49) == number,
                        "clockwise sector edge " + number);
                check(RouletteWheel.numberAtPointer(landing + revolutions - STEP * .49) == number,
                        "counter-clockwise sector edge " + number);
            }
            if (slot != 0 && slot != EXPECTED.length - 1) {
                check(RouletteWheel.isRed(number) != RouletteWheel.isRed(EXPECTED[slot + 1]),
                        "color alternation at " + number);
            }
        }
        check(!RouletteWheel.isRed(0) && !RouletteWheel.isRed(15) && RouletteWheel.isRed(32),
                "known pocket colors");
        check(RouletteWheel.numberAtPointer(-STEP) == 32, "counter-clockwise rotation");
        check(RouletteWheel.numberAtPointer(STEP) == 26, "clockwise rotation");
    }

    private static boolean nearAngle(double angle, double expected) {
        double difference = Math.abs(angle - expected);
        return Math.min(difference, 360.0 - difference) < 1e-8;
    }

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
}

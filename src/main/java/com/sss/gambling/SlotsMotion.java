package com.sss.gambling;

final class SlotsMotion {
    static final int REEL_ROWS = 42;
    private static final int[] SPEEDS = {1000, 500};

    private SlotsMotion() {}

    static int duration(int speed) {
        return SPEEDS[speed];
    }

    static int tokenDuration(int speed) {
        return speed == 0 ? 380 : 195;
    }

    static int tokenTravel(int speed) {
        return speed == 0 ? 320 : 160;
    }

    static double progress(int speed, double age, int column) {
        int begin = speed == 0 ? column * 27 : 0;
        return Math.max(0, Math.min(1, (age - begin) / (endAt(speed, column) - begin)));
    }

    static int endAt(int speed, int column) {
        return speed == 0 ? duration(0) - (5 - column) * 34 : duration(speed);
    }

    static double travel(double progress) {
        if (progress < .13) return -.20 * ease(progress / .13);
        double spin = (progress - .13) / .87;
        double landing = Math.max(0, (spin - .92) / .08);
        return -.20 + (REEL_ROWS + .20) * ease(spin) + .11 * Math.sin(Math.PI * landing) * landing;
    }

    private static double ease(double t) {
        return t * t * (3 - 2 * t);
    }

    static int[] fallOrigins(int removedRows, int first, int last) {
        int[] origins = new int[last - first];
        int row = last - 1;
        for (int oldRow = last - 1; oldRow >= first; oldRow--) {
            if ((removedRows & 1 << oldRow) == 0) origins[row-- - first] = oldRow;
        }
        // Unfilled cells enter as a continuous strip above this section of the reel.
        int offset = row - first + 1;
        for (; row >= first; row--) origins[row - first] = row - offset;
        return origins;
    }
}

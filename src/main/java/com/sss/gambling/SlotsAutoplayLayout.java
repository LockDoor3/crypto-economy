package com.sss.gambling;

/** Shared render and hit-test geometry for Slots autoplay presets. */
final class SlotsAutoplayLayout {
    private SlotsAutoplayLayout() {}

    static GamblingCards.Box preset(int x, int y, int width, int index) {
        int rowY = y + index / 4 * 24;
        if (index == 8) {
            // Infinity spans the two middle columns, preserving their inner gutter.
            var left = GamblingCards.rowCell(x, rowY, width, 20, 4, 3, 1);
            var right = GamblingCards.rowCell(x, rowY, width, 20, 4, 3, 2);
            return new GamblingCards.Box(left.x(), rowY, right.x() + right.w() - left.x(), 20);
        }
        return GamblingCards.rowCell(x, rowY, width, 20, 4, 3, index % 4);
    }
}

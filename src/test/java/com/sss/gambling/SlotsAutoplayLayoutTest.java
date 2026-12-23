package com.sss.gambling;

/** Direct regression for the geometry shared by modal painting and click handling. */
public final class SlotsAutoplayLayoutTest {
    public static void main(String[] args) {
        int x = 31, y = 41;
        for (int width = 100; width <= 272; width++) {
            for (int i = 0; i < 8; i++) {
                var expected = GamblingCards.rowCell(x, y + i / 4 * 24, width, 20, 4, 3, i % 4);
                require(expected.equals(SlotsAutoplayLayout.preset(x, y, width, i)), "numbered preset unchanged: " + i);
            }
            var infinity = SlotsAutoplayLayout.preset(x, y, width, 8);
            var left = SlotsAutoplayLayout.preset(x, y, width, 5);
            var right = SlotsAutoplayLayout.preset(x, y, width, 6);
            require(infinity.x() == left.x(), "left edge aligned to middle column");
            require(infinity.w() == left.w() + 3 + right.w(), "two-cell width including gutter");
            require(Math.abs(2 * (infinity.x() - x) + infinity.w() - width) <= 1, "centered at any width");
            require(infinity.y() == y + 48 && infinity.h() == 20, "same row gap and height");
            require(infinity.contains(infinity.x(), infinity.y())
                    && infinity.contains(infinity.x() + infinity.w() - 1, infinity.y() + 19)
                    && !infinity.contains(infinity.x() - 1, infinity.y())
                    && !infinity.contains(infinity.x() + infinity.w(), infinity.y()), "wide click target matches rendered button");
            require(!infinity.contains(x, infinity.y()), "retired leftmost button area no longer selects infinity");
        }
        System.out.println("Verified Slots infinity width, centering and click bounds at 173 modal widths.");
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
}

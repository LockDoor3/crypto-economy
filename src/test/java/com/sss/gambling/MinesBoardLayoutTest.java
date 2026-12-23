package com.sss.gambling;

public final class MinesBoardLayoutTest {
    public static void main(String[] args) {
        int cases = 0;
        for (boolean fullscreen : new boolean[]{false, true}) {
            for (int w = 150; w <= 1500; w += 7) for (int h = 100; h <= 960; h += 5) {
                var layout = GamblingLayout.target(w, h, fullscreen);
                int contentW = Math.max(layout.width(), GamblingLayout.MIN_CONTENT_WIDTH);
                int contentH = Math.max(layout.height(), GamblingLayout.MIN_CONTENT_HEIGHT);
                int frameWidth = contentW - layout.sidebar() - 3 * GamblingTheme.GAP - 22 - layout.controls();
                int frameHeight = contentH - 14 - 77 - 58 - 5;
                var grid = MinesBoardLayout.fit(frameWidth, frameHeight, fullscreen);
                int endX = frameWidth - grid.x(24) - grid.cell(), endY = frameHeight - grid.y(24) - grid.cell();
                check(Math.min(Math.min(grid.left(), endX), Math.min(grid.top(), endY)) >= MinesBoardLayout.FRAME_INSET,
                        "every tile is inset from its enclosing frame");
                check(Math.abs(grid.left() - endX) <= 1 && Math.abs(grid.top() - endY) <= 1, "grid is centred");
                check(grid.cell() > 0 && grid.cell() <= (fullscreen ? 94 : 40), "existing square tile cap");
                check(grid.x(1) - grid.x(0) == grid.cell() + grid.gap()
                        && grid.y(5) - grid.y(0) == grid.cell() + grid.gap(), "square pitch/hitboxes");
                check(grid.x(4) == grid.x(24) && grid.y(20) == grid.y(24) && grid.gap() >= 3, "25 distinct cells");
                cases++;
            }
        }
        System.out.println("Mines board margin / cell pitch verified in " + cases + " standard, fullscreen and compact layouts.");
    }

    private static void check(boolean ok, String description) {
        if (!ok) throw new AssertionError(description);
    }
}

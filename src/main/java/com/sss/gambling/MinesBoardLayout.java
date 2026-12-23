package com.sss.gambling;

/** Screen-space positions for 25 square tile widgets, measured inside the rendered frame. */
record MinesBoardLayout(int left, int top, int cell, int gap) {
    private static final int SIDE = 5;
    static final int FRAME_INSET = 8;

    static MinesBoardLayout fit(int width, int height, boolean fullscreen) {
        int span = Math.min(width, height) - 2 * FRAME_INSET;
        int gap = Math.max(3, Math.min(7, span / 21));
        int cell = Math.max(1, Math.min(fullscreen ? 94 : 40, (span - (SIDE - 1) * gap) / SIDE));
        int extent = SIDE * cell + (SIDE - 1) * gap;
        return new MinesBoardLayout((width - extent) / 2, (height - extent) / 2, cell, gap);
    }

    int x(int index) { return left + index % SIDE * (cell + gap); }
    int y(int index) { return top + index / SIDE * (cell + gap); }
}

package com.sss.gambling;

record GamblingLayout(int x, int y, int width, int height, int sidebar, int controls) {
    private static final int MARGIN = 6;
    static final int MIN_CONTENT_WIDTH = 300, MIN_CONTENT_HEIGHT = 228;
    private static final long PREPARE_MS = 50;
    private static final long RESIZE_MS = 300;

    static GamblingLayout target(int viewportWidth, int viewportHeight, boolean expanded) {
        int maximumWidth = Math.max(1, viewportWidth - 2 * MARGIN);
        int maximumHeight = Math.max(1, viewportHeight - 2 * MARGIN);
        int standardWidth = GamblingTheme.standardWindowWidth(viewportWidth);
        int standardHeight = GamblingTheme.standardWindowHeight(viewportHeight);
        int width = expanded ? Math.min(maximumWidth, Math.max(standardWidth, Math.round(viewportWidth * .86f))) : standardWidth;
        int height = expanded ? Math.min(maximumHeight, Math.max(standardHeight, Math.round(viewportHeight * .92f))) : standardHeight;
        return at(viewportWidth, viewportHeight, width, height);
    }

    private static GamblingLayout at(int viewportWidth, int viewportHeight, int width, int height) {
        int contentWidth = Math.max(MIN_CONTENT_WIDTH, width);
        int extra = Math.max(0, contentWidth - 600);
        int sidebar = Math.min(103 + Math.min(16, extra / 14), contentWidth / 3);
        int body = contentWidth - sidebar - GamblingTheme.GAP * 3;
        int controls = Math.min(Math.max(1, body / 2),
                Math.min(145 + Math.min(26, extra / 12), Math.max(88, body / 3)));
        return new GamblingLayout((viewportWidth - width) / 2, (viewportHeight - height) / 2,
                width, height, sidebar, controls);
    }

    record Transition(GamblingLayout from, GamblingLayout to, long started, long delay) {
        static Transition begin(GamblingLayout current, GamblingLayout target, long now, boolean interrupted) {
            return new Transition(current, target, now, interrupted ? 0 : PREPARE_MS);
        }

        boolean finished(long now) {
            return from.equals(to) || now - started >= delay + RESIZE_MS;
        }

        GamblingLayout at(int viewportWidth, int viewportHeight, long now) {
            if (finished(now)) return to;
            double t = ease((now - started - delay) / (double) RESIZE_MS);
            return GamblingLayout.at(viewportWidth, viewportHeight,
                    (int) Math.round(from.width + (to.width - from.width) * t),
                    (int) Math.round(from.height + (to.height - from.height) * t));
        }
    }

    static double ease(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }
}

package com.sss.cryptoeconomy.realty;

/** Shared coordinates for the catalogue and its order-history list. */
record RealtyBrowserLayout(int x, int y, int width, int height) {
    static final int INSET = com.sss.cryptoeconomy.LaptopLayoutGrid.PAD, BODY_TOP = 57,
            BODY_BOTTOM_GAP = 5*com.sss.cryptoeconomy.LaptopLayoutGrid.UNIT;
    static final int TITLE_BASELINE = 12, FOOTER_BUTTON_HEIGHT = 18, FOOTER_BUTTON_WIDTH = 94;
    private static final int MAX_WIDTH = 460, MAX_HEIGHT = 440;

    static RealtyBrowserLayout fit(int screenWidth, int screenHeight) {
        int w = Math.min(MAX_WIDTH, Math.max(0, screenWidth - 18)), h = panelHeight(screenHeight);
        return new RealtyBrowserLayout((screenWidth - w) / 2, (screenHeight - h) / 2, w, h);
    }

    static int panelHeight(int screenHeight) {
        return Math.min(MAX_HEIGHT, Math.max(0, screenHeight - (screenHeight >= 350 ? 8 : 18)));
    }

    int titleY() { return y + TITLE_BASELINE; }
    int bodyTop() { return y + BODY_TOP; }
    int bodyBottom() { return footerY() - BODY_BOTTOM_GAP; }
    int footerY() { return y + height - INSET - FOOTER_BUTTON_HEIGHT; }
    int counterY() { return footerY() - 11; }
    int centerX() { return x + width / 2; }
    int footerX() { return x + (width - FOOTER_BUTTON_WIDTH) / 2; }
}
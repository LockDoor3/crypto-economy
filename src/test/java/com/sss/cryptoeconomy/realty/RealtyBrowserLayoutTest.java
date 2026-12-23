package com.sss.cryptoeconomy.realty;

public final class RealtyBrowserLayoutTest {
    public static void main(String[] args) {
        int cases = 0;
        for (int w = 169; w <= 1120; w += 3) for (int h = 163; h <= 960; h += 3) {
            var box = RealtyBrowserLayout.fit(w, h);
            check(Math.abs(w - 2*box.x() - box.width()) <= 1, "centered width");
            check(Math.abs(h - 2*box.y() - box.height()) <= 1, "centered height");
            check(box.height() == RealtyCatalogScreen.panelHeight(h), "tall catalogue height preserved");
            check(box.titleY() + 9 < box.bodyTop() && box.bodyTop() == box.y()+57, "header clear of body");
            check(box.bodyBottom() - box.bodyTop() >= 32 + 8, "one full order inside scroll insets");
            check(box.counterY() >= box.bodyBottom() && box.counterY()+9 <= box.footerY(), "counter does not overlap");
            check(Math.abs(2*box.footerX() + RealtyBrowserLayout.FOOTER_BUTTON_WIDTH - 2*box.centerX()) <= 1,
                    "primary footer is centered");
            check(box.footerY() + RealtyBrowserLayout.FOOTER_BUTTON_HEIGHT == box.y()+box.height()-8, "footer bottom gap");
            cases++;
        }
        check(RealtyBrowserLayout.fit(500, 448).height()==440, "large catalogue and order list stay tall");
        System.out.println("Shared catalogue/orders geometry passed across " + cases + " viewports.");
    }
    private static void check(boolean ok, String detail) { if (!ok) throw new AssertionError(detail); }
}
package com.sss.cryptoeconomy.realty;

public final class RealtySpeedDialogLayoutTest {
    public static void main(String[] args) {
        int cases = 0;
        for (int w = 151; w <= 460; w++) for (int h = 145; h <= 440; h++) {
            var modal = RealtyOrderDetailLayout.speedDialog(9, 7, w, h);
            check(modal.x() >= 15 && modal.x() + modal.width() <= 9 + w - 6, "dialog fits width");
            check(modal.y() >= 7 && modal.y() + modal.height() <= 7 + h, "dialog fits height");
            for (int i = 0; i < 3; i++) check(modal.line(i) + 10 < modal.line(i + 1), "prices and ETA do not overlap");
            check(modal.line(3) + 10 < modal.toneRow(), "fee stays above status");
            check(modal.toneRow() + 10 <= modal.footer(), "status stays above confirm/cancel");
            for (int i = 0; i < 2; i++) {
                var cell = RealtyOrderDetailLayout.action(modal.width(), 8, 2, i);
                check(cell.width() >= 55 && cell.left() >= 8 && cell.left() + cell.width() <= modal.width() - 8,
                        "both modal actions fit even at minimum width");
            }
            int footer = 7 + h - 26;
            int content = RealtyOrderDetailLayout.upgradeContentFooter(footer, h, true);
            check(content + (RealtyOrderDetailLayout.hasUpgradeFooter(h) ? 22 : 0) == footer,
                    "upgrade action has space without moving baseline footer");
            var detail = RealtyOrderDetailLayout.forWindow(38, content, h, 9);
            check(detail.financeY() < detail.financeBottom(), "details retain finance area with upgrade action");
            cases++;
        }
        System.out.println("Upgrade modal and detail footer passed " + cases + " compact-to-tall cases.");
    }
    private static void check(boolean ok, String detail) { if (!ok) throw new AssertionError(detail); }
}
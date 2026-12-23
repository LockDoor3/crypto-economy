package com.sss.cryptoeconomy.realty;

public final class RealtyMaterialsFrameTest {
    public static void main(String[] args) {
        int cases = 0;
        for (int w = 260; w <= 900; w += 2) for (int h = 158; h <= 480; h += 2) {
            int pw = Math.min(610, w - 18), ph = Math.min(428, h - 8);
            int px = (w - pw) / 2, py = (h - ph) / 2;
            var frame = RealtyMaterialsScreen.ListFrame.of(px, py, pw, ph);
            int right = frame.x() + frame.width(), bottom = frame.y() + frame.height();
            int railX = frame.tableX() + frame.tableWidth() + 3;
            check(frame.x() == px + 8 && right == px + pw - 8, "balanced outside gutters");
            check(frame.y() == py + 64 && frame.listTop() == frame.y() + 25,
                    "sorting heading and summaries retain their vertically separate positions");
            check(frame.listBottom() - frame.listTop() >= 23, "one full row fits on compact screen");
            check(frame.tableX() == frame.x() + 4 && railX + RealtyScrollbar.WIDTH == right - 4,
                    "rows and scroll rail share one frame with symmetric insets");
            check(frame.listBottom() == bottom - 4 && bottom <= py + ph - 29,
                    "frame encloses visible rows but not Back");
            check(frame.summaryWidth() == frame.width(),
                    "right edge of Balance Remaining matches the table's outer edge");
            int footerTop = py + ph - 28;
            check(bottom <= footerTop - 5 && (frame.listBottom()-frame.listTop() == 23 || bottom == footerTop - 8),
                    "table and footer have equal exterior padding where a row fits");
            var waiting=RealtyMaterialsScreen.ListFrame.of(px,py,pw,ph,false,true);
            int waitStrip=RealtyMaterialsScreen.ListFrame.waitingStrip(ph,true);
            check(waiting.y()==frame.y() && waiting.listTop()==frame.listTop()+waitStrip && waiting.listBottom()-waiting.listTop()>=23,
                    "orange waiting strip never overlaps existing layout or removes the only visible row");
            check(waitStrip==0 ? ph<171 : waitStrip==22 && ph>=171,"compact waiting notice replaces the heading instead");
            boolean inline=ph<174;
            var filterFrame=RealtyMaterialsScreen.ListFrame.of(px,py,pw,ph,!inline);
            check(filterFrame.y()==py+(inline?64:87),"study controls leave summary and table separate");
            check(filterFrame.listBottom()-filterFrame.listTop()>=23,"study controls preserve a complete row");
            int tabsY=inline?py+5:filterFrame.y()-23;
            check(tabsY+19<=(inline?py+28:filterFrame.y()) && (inline || tabsY>=py+60),
                    "filter tabs don't overlap summary or table");
            int backRight=px+8+84, bookmarksWidth=Math.min(188,pw-16-84-6);
            check(px+pw-8-bookmarksWidth>=backRight+6,"bookmarks and Back fit without overlap");
            var modal=RealtyMissingMaterialsScreen.ModalLayout.fit(w,h);
            check(modal.x()>=0&&modal.y()>=0&&modal.x()+modal.width()<=w&&modal.y()+modal.height()<=h,
                    "material confirmation stays on screen");
            check(modal.listBottom()-modal.listTop()>=23&&modal.listBottom()<=modal.footer()-7
                    &&modal.footer()+18==modal.y()+modal.height()-7,"at least one row, separated warning and footer");
            check(modal.listLeft()-modal.x()==modal.x()+modal.width()-modal.listRight(),
                    "missing list has equal outer margins");
            check(modal.trackX()+RealtyScrollbar.WIDTH==modal.listRight()-4
                    &&modal.rowRight()==modal.trackX()-3,"scrollbar stays inside matching inset");
            if(modal.stackedFooter())check(modal.bookmarkY()+18+7==modal.footer()
                    &&modal.listBottom()<=modal.bookmarkY()-7,"JEI row is separate from list and bottom buttons");
            int buttons=modal.stackedFooter()?2:4;
            int lastRight=modal.listLeft()-7, firstWidth=modal.actionWidth(0,buttons);
            for(int i=0;i<buttons;i++){
                int x=modal.actionX(i,buttons), buttonWidth=modal.actionWidth(i,buttons);
                check(x-lastRight==7&&buttonWidth>=40&&Math.abs(buttonWidth-firstWidth)<=1,
                        "four actions fit with even widths and seven pixel gaps");
                lastRight=x+buttonWidth;
            }
            check(lastRight==modal.listRight(),"actions align to both outer edges");
            cases++;
        }
        System.out.println("Materials frame geometry passed on " + cases + " compact-to-wide viewports.");
    }

    private static void check(boolean ok, String detail) { if (!ok) throw new AssertionError(detail); }
}
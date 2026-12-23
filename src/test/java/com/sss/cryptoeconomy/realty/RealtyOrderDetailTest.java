package com.sss.cryptoeconomy.realty;

import java.util.UUID;

/** Stable geometry and observed-time projection without running Minecraft. */
public final class RealtyOrderDetailTest {
    private static final UUID ORDER = UUID.fromString("12345678-9abc-4def-9123-456789abcdef");
    private static final String RUNNING = "in_progress";
    private static final long CREATED = 10_000;

    public static void main(String[] args) {
        layout();
        centeredTrackAndDrag();
        for(int w=151;w<=460;w++)for(int n=2;n<=4;n++){
            var a=RealtyOrderDetailLayout.timingCell(w,0);
            var b=RealtyOrderDetailLayout.timingCell(w,1);
            check(a.left()==w-b.left()-b.width() && b.left()-a.left()-a.width()==a.left()
                    && Math.abs(a.width()-b.width())<=1,"time cards use one symmetric inset and gap");
            int next=8;
            for(int i=0;i<n;i++){
                var cell=RealtyOrderDetailLayout.action(w,8,n,i);
                check(cell.left()==next&&cell.width()>=30,"no overlap/empty pause control");
                next=cell.left()+cell.width()+4;
            }
            check(next-4==w-8,"footer right edge");
        }
        estimation();
        burstAndTimeFormatting();
        System.out.println("Verified Real Estate order detail bounds at 126 heights; elapsed, multiple-sample ETA, "
                + "paused/unknown/terminal states, and rounded duration parts.");
    }

    private static void centeredTrackAndDrag() {
        for(int w=120;w<=640;w++){
            var bar=RealtyOrderDetailLayout.orderTrack(w);
            check(bar.left()+bar.right()==w&&bar.center()==w/2&&bar.width()>0,"centered progress at "+w);
            check(bar.left()>=bar.statusWidth()+13&&w-bar.right()>=bar.endCountWidth()+13,"progress clears both captions");
        }
        var scroll=new com.sss.cryptoeconomy.SmoothScrollPosition();
        scroll.drag(1.5,4,0);
        check(scroll.first()==1&&scroll.displacement(36)==18,"drag does not snap to whole rows");
        scroll.update(2,4,35_000_000);
        check(scroll.position()>1.5&&scroll.position()<2,"release glides to its row");
        scroll.update(2,4,105_000_000);
        check(scroll.position()==2,"settles at requested row");
    }

    private static void layout() {
        for (int height = 145; height <= 270; height++) {
            int top = 40, footer = top + height - 57;
            var l = RealtyOrderDetailLayout.forWindow(top, footer, height, 9);
            check(l.timeY() >= top + 34 && l.timeHeight() >= 18, "timing follows progress: " + height);
            check(l.timeY() + l.timeHeight() < l.financeY(), "cards do not overlap");
            check(l.financeBottom() < footer - 4, "financial frame stays inside details");
            check(l.financeY() < l.headTop() && l.headingY() + 9 < l.rowsY(), "heading clipped");
            check(l.headTop()-l.financeY()==l.financeBottom()-l.rowsBottom(), "equal vertical table padding");
            check(RealtyOrderDetailLayout.detailBottom(footer)-l.financeBottom()==RealtyOrderDetailLayout.PANEL_INSET,
                    "finance frame inset matches timing sides");
            for(int i=0;i<l.visibleRows();i++){
                check(l.rowTextY(i,9)-l.rowTop(i)==l.rowTop(i)+l.step()-l.rowTextY(i,9)-9,"text vertically centered");
                if(i>0)check(l.rowTop(i-1)+l.step()==l.rowTop(i),"no gaps between row bands");
            }
            check(l.visibleRows() >= 1 && l.rowsY() + (l.visibleRows() - 1) * l.step() + 9 <= l.rowsBottom()
                    && l.rowsBottom() < l.financeBottom(), "a row is lost or hidden behind footer: " + height);
            check(l.maxScroll(l.visibleRows() + 3) == 3 && l.maxScroll(0) == 0, "scroll range");
        }
        check(RealtyOrderDetailLayout.forWindow(40, 253, 270, 9).visibleRows() >= 7, "standard financial rows fit");
    }

    private static void estimation() {
        var clock = new RealtyOrderTiming();
        var wait = read(clock, "waiting", 0, 20, 300);
        check(wait.elapsedMs() == 300 && wait.phase() == RealtyOrderTiming.Phase.WAITING
                && RealtyOrderTiming.isBuilding("clearing"), "server wait and clearing remain active and cancellable");
        var paused=read(clock,"paused_by_player",0,20,600);
        check(paused.phase()==RealtyOrderTiming.Phase.PAUSED&&paused.elapsedMs()==600&&paused.remainingMs()==-1
                &&RealtyOrderTiming.isBuilding("paused_by_player"),"paused row stays resumable and cancellable with no ETA");
        var initial = read(clock, RUNNING, 0, 20, 1_000);
        check(initial.elapsedMs() == 1_000 && initial.phase() == RealtyOrderTiming.Phase.ESTIMATING,
                "elapsed starts at purchase; no invented initial rate");
        check(read(clock, RUNNING, 2, 20, 2_200).phase() == RealtyOrderTiming.Phase.ESTIMATING, "one sample");
        var result = read(clock, RUNNING, 4, 20, 3_400);
        check(result.remainingMs() == 9_600 && result.phase() == RealtyOrderTiming.Phase.ESTIMATE, "actual operation pace");
        check(read(clock, RUNNING, 4, 20, 4_800).phase() == RealtyOrderTiming.Phase.ESTIMATE, "bursty cadence isn't a pause");
        var waiting = read(clock, RUNNING, 4, 20, 9_400);
        check(waiting.phase() == RealtyOrderTiming.Phase.WAITING && waiting.remainingMs() == RealtyOrderTiming.UNKNOWN,
                "no distance or pause reason is fabricated");
        check(read(clock, RUNNING, 5, 20, 9_500).phase() == RealtyOrderTiming.Phase.ESTIMATING, "resume relearns");
        check(read(clock, RUNNING, 7, 20, 10_700).phase() == RealtyOrderTiming.Phase.ESTIMATING, "resume needs two movements");
        check(read(clock, RUNNING, 9, 20, 11_900).remainingMs() == 6_600, "resume ignores pause");
        check(read(clock, RUNNING, 20, 20, 14_000).phase() == RealtyOrderTiming.Phase.FINISHING, "no ETA for settlement");
        for (String end : new String[]{"completed", "cancelled", "refund_pending", ""}) {
            var terminal = read(clock, end, 20, 20, 15_000);
            check(terminal.elapsedMs() == RealtyOrderTiming.UNKNOWN
                    && terminal.remainingMs() == RealtyOrderTiming.UNKNOWN, "legacy receipt has no completion time");
        }
        var invalid = clock.read(ORDER, RUNNING, 1, 21, CREATED, CREATED - 1, 30_000);
        check(invalid.elapsedMs() == RealtyOrderTiming.UNKNOWN, "clock moved backwards");
    }

    private static void burstAndTimeFormatting() {
        var clock = new RealtyOrderTiming();
        read(clock, RUNNING, 0, 1_100_000, 1_000);
        for (int j = 1; j <= 3; j++) read(clock, RUNNING, j * 50, 1_100_000, 1_000 + j * 1_000);
        check(read(clock, RUNNING, 150, 1_100_000, 4_100).remainingMs() == 21_997_000, "large build batch cadence");
        check(read(clock, RUNNING, 50, 100, 4_200).phase() == RealtyOrderTiming.Phase.ESTIMATING, "different total resets");
        var sec = RealtyOrderTiming.duration(1_499, false);
        var rounded = RealtyOrderTiming.duration(1_499, true);
        check(sec.count() == 1 && sec.unit() == RealtyOrderTiming.Unit.SECOND && rounded.count() == 2, "round approximate time up");
        var duration = RealtyOrderTiming.duration(27 * 3_600_000L + 53_000, false);
        check(duration.count() == 1 && duration.unit() == RealtyOrderTiming.Unit.DAY
                && duration.tail() == 3 && duration.tailUnit() == RealtyOrderTiming.Unit.HOUR, "long localized duration");
        var minute = RealtyOrderTiming.duration(135_999, false);
        check(minute.count() == 2 && minute.unit() == RealtyOrderTiming.Unit.MINUTE
                && minute.tail() == 15 && minute.tailUnit() == RealtyOrderTiming.Unit.SECOND, "short localized duration");
    }

    private static RealtyOrderTiming.View read(RealtyOrderTiming clock, String status, int placed, int blocks, long now) {
        return clock.read(ORDER, status, placed, blocks, CREATED, CREATED + now, now);
    }

    private static void check(boolean ok, String failure) {
        if (!ok) throw new AssertionError(failure);
    }
}

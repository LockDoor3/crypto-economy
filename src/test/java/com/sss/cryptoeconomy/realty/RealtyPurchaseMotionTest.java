package com.sss.cryptoeconomy.realty;

public final class RealtyPurchaseMotionTest {
    public static void main(String[] args) {
        var before = RealtyPurchaseMotion.frame(-1);
        var opening = RealtyPurchaseMotion.frame(400);
        var steady = RealtyPurchaseMotion.frame(1_000);
        var closing = RealtyPurchaseMotion.frame(6_500);
        var expired = RealtyPurchaseMotion.frame(7_000);
        check(RealtyPurchaseMotion.DURATION_MS == 7_000, "seven-second completion banner");
        check(RealtyPurchaseMotion.animatedCents(1000, 450) == 0
                && RealtyPurchaseMotion.animatedCents(1000, 575) == 875,
                "same cubic ease-out as the Gambling counter");
        long last = 0;
        for (long age = 0; age <= 701; age++) {
            long amount = RealtyPurchaseMotion.animatedCents(Long.MAX_VALUE, age);
            check(amount >= last, "settled amount animation never overflows or decreases");
            last = amount;
        }
        check(last == Long.MAX_VALUE, "exact final amount");
        check(before.alpha() == 0 && expired.alpha() == 0, "fade starts and ends at zero");
        check(steady.alpha() == 1 && steady.line() == 1 && steady.priceAlpha() == 1, "full settled banner");
        check(opening.alpha() > 0 && opening.alpha() < 1 && opening.line() > 0 && opening.line() < 1
                && opening.priceAlpha() > 0 && opening.priceAlpha() < 1 && opening.priceOffset() > 0, "entry animation");
        check(closing.alpha() > 0 && closing.alpha() < 1 && closing.priceOffset() == 0, "exit animation");
        check(RealtyPurchaseMotion.frame(180).priceAlpha() == 0, "price waits for the divider");
        check(RealtyPurchaseMotion.layout(640, 360, 9, 60).scale() == 2, "normal viewport banner uses half the previous display scale");
        var desktop=RealtyPurchaseMotion.layout(640,360,9,60);
        var shortLine=RealtyPurchaseMotion.titleLine(50,desktop,640,2);
        var longLine=RealtyPurchaseMotion.titleLine(240,desktop,640,2);
        check(longLine.halfLength()>shortLine.halfLength()
                &&Math.abs((2*longLine.halfLength()-240*longLine.titleScale())*desktop.scale()*2-15)<.01,
                "dynamic divider follows real title width plus 15 physical pixels");
        check(RealtyPurchaseMotion.millionGlow(100_000_000L,1200)==0,"exactly one million is not above threshold");
        check(RealtyPurchaseMotion.millionGlow(100_000_001L,699)==0
                &&RealtyPurchaseMotion.millionGlow(100_000_001L,700)==0
                &&RealtyPurchaseMotion.millionGlow(100_000_001L,940)>0,"glow starts only after counting settles");
        check(RealtyPurchaseMotion.millionGlow(Long.MAX_VALUE,7000)==0,"expired glow stops");
        check(RealtyPurchaseMotion.priceColor(100_000_000L,1200)==0x76efa3
                &&RealtyPurchaseMotion.priceColor(100_000_001L,699)==0x76efa3
                &&RealtyPurchaseMotion.priceColor(100_000_001L,700)==0xffd36a,"gold only when above one million and count has settled");
        check(RealtyPurchaseMotion.glowSweep(700)==-1&&RealtyPurchaseMotion.glowSweep(3100)==1
                &&RealtyPurchaseMotion.glowSweep(5500)==-1,"highlight period tripled to 4.8 seconds");

        for(long age=700;age<7000;age++){
            float glow=RealtyPurchaseMotion.millionGlow(100_000_001L,age),sweep=RealtyPurchaseMotion.glowSweep(age);
            check(glow>=0&&glow<=1&&sweep>=-1&&sweep<=1,"bounded glow and moving highlight");
        }
        String forty="x".repeat(40);
        check(RealtyPurchaseMotion.title(forty).equals(forty),"all forty characters visible");
        check(RealtyPurchaseMotion.title(forty+"extra").equals("x".repeat(39)+"\u2026"),"longer titles capped at forty");
        String unicode="x".repeat(38)+"\ud83c\udfe0"+"yz";
        check(RealtyPurchaseMotion.title(unicode).equals("x".repeat(38)+"\ud83c\udfe0\u2026"),"no split supplementary character");
        check(longLine.titleScale()==1f,"40-character usual title fits desktop at normal scale");
        for (int w=32;w<=900;w+=11) for (int h=40;h<=550;h+=11) for (int price : new int[]{24,60,130,210}) {
            var layout = RealtyPurchaseMotion.layout(w,h,9,price);
            if (layout.scale() == 0) continue;
            check(layout.centerX() == w / 2 && layout.y() >= 7.99, "centered and within viewport");
            for(int titleWidth:new int[]{20,50,240,400}) for(double guiScale:new double[]{1,2,3,4,6}) {
                var fit=RealtyPurchaseMotion.titleLine(titleWidth,layout,w,guiScale);
                float displayed=layout.scale()*fit.titleScale()*titleWidth;
                float line=layout.scale()*2*fit.halfLength();
                check(fit.titleScale()>0&&fit.titleScale()<=1&&displayed<=w-18+.01
                        &&line<=w-18+.01&&line>=displayed,"title and centered divider stay within viewport");
                check(Math.abs((line-displayed)*guiScale-15)<.02,"exact 15 physical pixels on supported viewport");
                check(Math.abs(fit.verticalScale()*layout.scale()*guiScale-Math.min(1,layout.scale()*guiScale))<.001,
                        "one physical pixel feather unless a very small viewport needs thinner to avoid overlap");
            }
            check(layout.scale() * price < w - 17,"exact price fits width");
            check(layout.y() + 30 * layout.scale() <= h - Math.min(74,Math.max(33,h*2/5))+.01,
                    "price never overlaps reserved XP/action-bar area");
        }
        check("$1,234.56".equals(RealtyPurchaseBanner.formatPrice(123456)), "exact signed price formatting");
        check("$92,233,720,368,547,758.07".equals(RealtyPurchaseBanner.formatPrice(Long.MAX_VALUE)), "large exact cents");
        var complete = terminal("completed", 2);
        check(RealtyBuild.completionNoticeAllowed(complete, false), "new successful completion");
        check(!RealtyBuild.completionNoticeAllowed(complete, true), "replayed terminal receipt");
        check(!RealtyBuild.completionNoticeAllowed(terminal("cancelled", 1), false), "cancelled build");
        check(!RealtyBuild.completionNoticeAllowed(terminal("completed", 1), false), "unfinished build");
        var approved=terminal("completed_partial",1);
        check(RealtyBuild.completionNoticeAllowed(approved,false),"approved skips still produce a completion banner");
        check(RealtyBuild.completionNoticeAllowed(terminal("completed_partial",0),false),"even if every outstanding block was approved for skipping");
        check(!RealtyBuild.completionNoticeAllowed(approved,true),"replayed partial order does not announce again");
        check(!RealtyBuild.completionNoticeAllowed(terminal("waiting_materials",1),false),"waiting is not completed");
        check(RealtyBuild.successfulStatus(approved.status())&& !RealtyBuild.successfulStatus("cancelled"),
                "history treats confirmed skips as success, not cancellation");
        for(int w=145;w<=640;w++){
            var lane=RealtyOrderDetailLayout.orderTrack(w);
            check(lane.width()>0&&lane.left()==13+Math.max(lane.statusWidth(),lane.endCountWidth())&&lane.right()==w-lane.left()&&lane.center()==w/2,
                    "stable columns within each card width");
            check(RealtyOrderDetailLayout.progressFill(lane.width(),1,2,true)==lane.width(),"completed card fills the fixed rail");
            check(RealtyOrderDetailLayout.progressFill(lane.width(),1,2,false)==lane.width()/2,"unfinished progress keeps real fraction");
        }
        System.out.println("Completion animation, timing, final price, replay and responsive HUD layout passed.");
    }
    private static RealtyBuild.Order terminal(String status, int placed) {
        return new RealtyBuild.Order(java.util.UUID.randomUUID(), "House", status, placed, 2,
                1300, 1200, 100, 0, 5, 0, 0, 0, 0, 100, 100, 200, 200, false, false);
    }
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}
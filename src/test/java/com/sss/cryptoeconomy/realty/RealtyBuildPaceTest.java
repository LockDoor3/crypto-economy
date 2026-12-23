package com.sss.cryptoeconomy.realty;

public final class RealtyBuildPaceTest {
    public static void main(String[] args) {
        counts(2, 1, 0, 0, 1, 1);          // unchanged ordinary cadence
        counts(50, 1, 2, 3, 3, 3);        // unchanged fast cadence
        counts(100, 1, 5, 5, 5, 5);
        counts(101, 5, 0, 0, 25, 26);
        counts(200, 5, 0, 0, 50, 50);
        counts(201, 20, 0, 0, 0, 201);
        counts(250, 20, 0, 0, 0, 250);
        counts(256, 20, 0, 0, 0, 256);

        counts(750, 20, 0, 0, 0, 750);
        var quick = new RealtyBuildPace(750);
        check(quick.dispatch(0)==0 && quick.dispatch(19)==750 && quick.dispatch(5000)==750
                && quick.dispatch(5000)==0, "upper rate never catches up a dropped dispatch");
        check(!quick.withinTime(1, RealtyBuildPace.MAX_BATCH_NANOS), "large fast always yields at quota");

        var pauses = new RealtyBuildPace(101);
        check(pauses.dispatch(0) == 0 && pauses.dispatch(4) == 25, "first eligible batch");
        // No ticks dispatched while the owner is absent; the first observed tick gets only one regular batch.
        check(pauses.dispatch(101) == 25 && pauses.dispatch(101) == 0 && pauses.dispatch(105) == 0
                && pauses.dispatch(106) == 25 && pauses.dispatch(111) == 26, "no missed-tick backlog");
        var unloaded = new RealtyBuildPace(250);
        check(unloaded.dispatch(0) == 0 && unloaded.dispatch(19) == 250, "one second cadence");
        // The build loop may be unable to use this allowance because a chunk is unloaded or lagged.
        check(unloaded.dispatch(20) == 0 && unloaded.dispatch(39) == 250, "an unused allowance is not banked");

        check(unloaded.withinTime(0, Long.MAX_VALUE), "don’t starve the first block");
        check(unloaded.withinTime(1, RealtyBuildPace.MAX_BATCH_NANOS - 1), "within batch time quota");
        check(!unloaded.withinTime(1, RealtyBuildPace.MAX_BATCH_NANOS), "defer rest after elapsed batch time");
        check(new RealtyBuildPace(50).withinTime(1, Long.MAX_VALUE), "legacy small-tick dispatch unchanged");

        var wrapped = new RealtyBuildPace(200);
        int start = Integer.MAX_VALUE - 2;
        for (int i = 0; i < 10; i++) check(wrapped.dispatch(start+i) == ((i+1)%5==0?50:0), "counter wrap");
        for (int rate : new int[]{0, -1, 751, Integer.MAX_VALUE}) {
            try {
                new RealtyBuildPace(rate);
                throw new AssertionError("invalid or unbounded speed accepted");
            } catch (IllegalArgumentException expected) { }
        }
        System.out.println("Realty dispatch cadence, boundary rates, time ceiling and no-catch-up checks passed.");
    }

    private static void counts(int rate,int interval,int tickOne,int tickTwo,int tickTen,int tickTwenty) {
        var clock = new RealtyBuildPace(rate);
        int total = 0;
        for(int tick=1;tick<=20;tick++){
            int allowance = clock.dispatch(tick);
            total += allowance;
            check(allowance <= RealtyBuildPace.MAX_BLOCKS_PER_DISPATCH, "hard batch cap");
            if (tick % interval != 0) check(allowance == 0, "dispatch outside cadence");
            if (tick==1) check(allowance == tickOne, "first tick " + rate);
            if (tick==2) check(allowance == tickTwo, "second tick " + rate);
            if (tick==10) check(allowance == tickTen, "tenth tick " + rate);
            if (tick==20) check(allowance == tickTwenty, "twentieth tick " + rate);
        }
        check(total == rate, "wrong ideal accumulative rate for " + rate + ": " + total);
    }

    private static void check(boolean pass,String what){if(!pass)throw new AssertionError(what);}
}

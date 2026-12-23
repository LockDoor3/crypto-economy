package com.sss.cryptoeconomy.realty;

public final class RealtyNewPaceTest {
    public static void main(String[] args) {
        regular(RealtySpeed.SLOW, 500, 4);
        regular(RealtySpeed.NORMAL, 1_500, 10);
        regular(RealtySpeed.FAST, 3_500, 50);
        check(RealtySpeed.VERY_FAST.cents() == 7_500 && RealtySpeed.VERY_FAST.blocksPerSecond() == 200,
                "very fast tariff and rate");
        var burst = new RealtyBuildPace(RealtySpeed.VERY_FAST);
        int start = Integer.MAX_VALUE - 4;
        for (int i = 0; i < 40; i++)
            check(burst.dispatch(start + i) == (i % 20 == 19 ? 200 : 0), "one batch per second, including tick wrap");
        check(burst.batched() && burst.dispatch(start + 300) == 200 && burst.dispatch(start + 300) == 0,
                "missed very fast batches are never accumulated");
        quota(burst);
        burst.resetForResume();
        check(burst.dispatch(400) == 0 && burst.dispatch(418) == 0 && burst.dispatch(419) == 200,
                "very fast resume schedules a new one-second batch");

        check(RealtySpeed.INSTANT.cents() == 15_000 && RealtySpeed.INSTANT.blocksPerSecond() == 0,
                "instant tariff and special mode");
        var instant = new RealtyBuildPace(RealtySpeed.INSTANT);
        int cap = RealtyBuildPace.MAX_BLOCKS_PER_DISPATCH;
        check(instant.batched() && instant.dispatch(0) == cap && instant.dispatch(0) == 0
                && instant.dispatch(1) == cap && instant.dispatch(2_000) == cap,
                "instant can begin immediately, without banked work or extra dispatches");
        quota(instant);
        instant.resetForResume();
        check(instant.dispatch(2_001) == cap, "instant eligible on first resumed tick");
        System.out.println("Five Realty tariffs, regular cadence, 200-block bursts and bounded immediate dispatch passed.");
    }

    private static void regular(RealtySpeed speed, long cents, int perSecond) {
        check(speed.cents() == cents && speed.blocksPerSecond() == perSecond, speed + " terms");
        var pace = new RealtyBuildPace(speed);
        check(!pace.batched(), speed + " is not a batch");
        int total = 0;
        for (int tick = 0; tick < 20; tick++) {
            int steps = pace.dispatch(tick);
            check(steps >= 0 && steps <= (perSecond+19)/20, speed + " spreads work across server ticks");
            total += steps;
        }
        check(total == perSecond, speed + " one-second allowance");
    }

    private static void quota(RealtyBuildPace pace) {
        check(pace.withinTime(0, Long.MAX_VALUE), "first block cannot starve");
        check(pace.withinTime(1, RealtyBuildPace.MAX_BATCH_NANOS - 1), "up to the time allowance");
        check(!pace.withinTime(1, RealtyBuildPace.MAX_BATCH_NANOS), "yield at the time cap");
    }

    private static void check(boolean pass, String what) {
        if (!pass) throw new AssertionError(what);
    }
}

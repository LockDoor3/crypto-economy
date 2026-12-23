package com.sss.cryptoeconomy.realty;

import java.util.UUID;

/** UI projection from real consumed operation counts; independent of nominal server cadence. */
final class RealtyOrderTiming {
    static final long UNKNOWN = -1;
    private static final long SAMPLE_MS = 2_400, STALL_MS = 6_000;

    enum Phase { ESTIMATING, ESTIMATE, WAITING, PAUSED, FINISHING, UNAVAILABLE }
    record View(long elapsedMs, long remainingMs, Phase phase) {}

    enum Unit {
        SECOND(1), MINUTE(60), HOUR(3_600), DAY(86_400);
        final int seconds;
        Unit(int seconds) { this.seconds = seconds; }
    }

    record Duration(long count, Unit unit, long tail, Unit tailUnit) {}

    private UUID id;
    private int total, count, baseline, advances;
    private long observedAt, lastProgress;
    private double millisPerStep;

    void reset() { id = null; }

    static boolean isBuilding(String status) {
        return "in_progress".equals(status) || "waiting".equals(status) || "clearing".equals(status) || paused(status);
    }

    private static boolean paused(String status) {
        return "paused_by_player".equals(status) || "waiting_materials".equals(status)
                || "waiting_obstacle".equals(status) || "waiting_space".equals(status) || "waiting_terrain".equals(status) || "waiting_dimension".equals(status);
    }

    View read(UUID orderId, String status, int placed, int blocks, long createdAt, long wallNow, long now) {
        if (!isBuilding(status) || orderId == null || blocks <= 0 || placed < 0 || placed > blocks) {
            reset();
            // The history stores when the order was created, not when it stopped.
            return new View(UNKNOWN, UNKNOWN, Phase.UNAVAILABLE);
        }
        long elapsed = createdAt > 0 && wallNow >= createdAt ? wallNow - createdAt : UNKNOWN;
        if (placed == blocks) return new View(elapsed, UNKNOWN, Phase.FINISHING);
        if (paused(status)) {
            reset(); // do not carry a stale estimate across a deliberate pause
            return new View(elapsed, UNKNOWN, Phase.PAUSED);
        }
        if ("waiting".equals(status)) {
            reset();
            return new View(elapsed, UNKNOWN, Phase.WAITING);
        }

        if (!orderId.equals(id) || total != blocks || placed < count || now < lastProgress) {
            id = orderId;
            total = blocks;
            begin(placed, now);
        } else if (placed > count) {
            if (now - lastProgress >= STALL_MS) {
                // A resumed build needs new observations; never include a long wait in its rate.
                begin(placed, now);
            } else {
                count = placed;
                lastProgress = now;
                long sampleTime = now - observedAt;
                if (++advances >= 2 && sampleTime >= SAMPLE_MS) {
                    double recent = sampleTime / (double)(count - baseline);
                    millisPerStep = millisPerStep > 0 ? .65 * millisPerStep + .35 * recent : recent;
                    observedAt = now;
                    baseline = count;
                    advances = 0;
                }
            }
        }
        if (now - lastProgress >= STALL_MS) return new View(elapsed, UNKNOWN, Phase.WAITING);
        if (millisPerStep <= 0) return new View(elapsed, UNKNOWN, Phase.ESTIMATING);
        long left = Math.max(1, (long)Math.ceil((blocks - placed) * millisPerStep));
        return new View(elapsed, left, Phase.ESTIMATE);
    }

    private void begin(int placed, long now) {
        count = baseline = placed;
        observedAt = lastProgress = now;
        advances = 0;
        millisPerStep = 0;
    }

    static Duration duration(long millis, boolean roundUp) {
        if (millis < 0) throw new IllegalArgumentException("Unknown order duration");
        long seconds = millis / 1_000 + (roundUp && millis % 1_000 != 0 ? 1 : 0);
        Unit major = seconds >= Unit.DAY.seconds ? Unit.DAY : seconds >= Unit.HOUR.seconds ? Unit.HOUR
                : seconds >= Unit.MINUTE.seconds ? Unit.MINUTE : Unit.SECOND;
        Unit minor = switch (major) {
            case DAY -> Unit.HOUR;
            case HOUR -> Unit.MINUTE;
            case MINUTE, SECOND -> Unit.SECOND;
        };
        return new Duration(seconds / major.seconds, major, seconds % major.seconds / minor.seconds, minor);
    }
}

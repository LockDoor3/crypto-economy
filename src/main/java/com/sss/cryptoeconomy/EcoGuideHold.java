package com.sss.cryptoeconomy;

import java.util.Objects;

/** A single sustained gesture; no wall-clock or render-FPS dependence. */
final class EcoGuideHold {
    static final int TICKS = 10;
    private Object lastTarget;
    private int ticks;
    private boolean latched;

    boolean tick(Object target, boolean down) {
        if (!down) latched = false;
        if (!Objects.equals(target, lastTarget)) {
            lastTarget = target;
            ticks = 0;
        }
        if (target == null || latched) {
            ticks = 0;
            return false;
        }
        if (!down) {
            ticks = Math.max(0, ticks - 2);
            return false;
        }
        if (++ticks < TICKS) return false;
        ticks = 0;
        latched = true;
        return true;
    }

    int progress(Object target) {
        return target != null && Objects.equals(target, lastTarget) ? ticks : 0;
    }

    void clear() {
        lastTarget = null;
        ticks = 0;
        latched = false;
    }
}

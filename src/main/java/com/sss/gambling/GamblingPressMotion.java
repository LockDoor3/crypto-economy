package com.sss.gambling;

/** Pure visual state of a single control. A physical mouse press also consumes its
 * held-hover entry; replacing the widget during navigation transfers the same pulse. */
final class GamblingPressMotion {
    private static final long NEVER=Long.MIN_VALUE;
    private static final int HOLD_MS=70;
    private long frame,pressedAt=NEVER;
    private boolean heldOver;
    private float depression;

    GamblingPressMotion(long now){frame=now;}

    void press(long now,boolean mouse){
        pressedAt=now;
        if(mouse)heldOver=true;
    }

    void held(boolean pointed,boolean leftHeld,long now){
        boolean over=pointed&&leftHeld;
        if(over&&!heldOver)pressedAt=now;
        heldOver=over;
    }

    // Same 46 ms easing and 70 ms press as EconomyStyle.Motion. Navigation may hold
    // the face down until the existing frame gate consumes the already-queued action.
    float update(long now,boolean forced){
        float dt=(float)-Math.expm1(-Math.max(0,now-frame)/46.0);
        if(forced)depression=1f;
        else depression+=((pressedAt!=NEVER&&now>=pressedAt&&now-pressedAt<HOLD_MS?1f:0f)-depression)*dt;
        frame=now;
        return depression;
    }

    void inherit(GamblingPressMotion previous){
        frame=previous.frame;
        pressedAt=previous.pressedAt;
        depression=previous.depression;
        heldOver=previous.heldOver;
    }
}

package com.sss.cryptoeconomy.client;

/** Visual press once on entry while the left button is down; never dispatches input. */
public final class HoverPressPulse {
    private boolean heldOver;

    public boolean update(boolean pointed, boolean leftHeld) {
        boolean next = pointed && leftHeld;
        boolean pulse = next && !heldOver;
        heldOver = next;
        return pulse;
    }
}

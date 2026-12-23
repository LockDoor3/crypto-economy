package com.sss.cryptoeconomy.client;

public final class HoverPressPulseTest {
    public static void main(String[] args) {
        var first = new HoverPressPulse();
        var second = new HoverPressPulse();
        check(!first.update(true, false), "hover alone");
        check(first.update(true, true), "starts over first tab");
        check(!first.update(true, true), "hold must not repeat");
        check(!first.update(false, true) && second.update(true, true), "move to second tab");
        check(!second.update(false, true) && first.update(true, true), "return to first tab");
        check(!first.update(true, false) && first.update(true, true), "release resets");
        check(!first.update(false, true), "hidden or blocked tab");
        System.out.println("Held hover press checks passed.");
    }

    private static void check(boolean pass, String message) {
        if (!pass) throw new AssertionError(message);
    }
}

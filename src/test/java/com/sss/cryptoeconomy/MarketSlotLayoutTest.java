package com.sss.cryptoeconomy;

import java.util.HashSet;
import java.util.Set;

/** Standalone contract test for the basic/advanced market and its stock controls. */
public final class MarketSlotLayoutTest {
    private static final int LESS = 2, MORE = 3, SHIFT_MORE = 4, SHIFT_LESS = 5;

    private static void equal(int expected, int actual, String label) {
        if (expected != actual) throw new AssertionError(label + ": expected " + expected + ", got " + actual);
    }

    private static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    private static void layout(boolean advanced) {
        int lanes = advanced ? 9 : 1, total = 2 * lanes + 1;
        equal(lanes, MarketSlotLayout.lanes(advanced), "lanes");
        equal(total, MarketSlotLayout.size(advanced), "physical slots");
        equal(0, MarketSlotLayout.input(0), "legacy input");
        equal(1, MarketSlotLayout.output(0), "legacy output");
        equal(2, MarketSlotLayout.TEMPLATE, "legacy sample");

        Set<Integer> inputs = new HashSet<>(), outputs = new HashSet<>();
        for (int lane = 0; lane < lanes; lane++) {
            int in = MarketSlotLayout.input(lane), out = MarketSlotLayout.output(lane);
            check(in >= 0 && in < total && inputs.add(in), "duplicate/out-of-range input at lane " + lane);
            check(out >= 0 && out < total && outputs.add(out), "duplicate/out-of-range output at lane " + lane);
        }
        check(!inputs.contains(MarketSlotLayout.TEMPLATE) && !outputs.contains(MarketSlotLayout.TEMPLATE),
              "the sample must not be an automation slot");
        for (int s = -1; s <= total; s++) {
            boolean input = inputs.contains(s), output = outputs.contains(s);
            check(MarketSlotLayout.isInput(s, advanced) == input, "input mapping for slot " + s);
            check(MarketSlotLayout.isOutput(s, advanced) == output, "output mapping for slot " + s);
            if (s >= 0 && s < total && s != MarketSlotLayout.TEMPLATE) {
                check(input != output, "every non-sample slot must have exactly one role: " + s);
            }
        }
    }

    private static void controls(boolean advanced) {
        MarketInterfaceLayout l=advanced?MarketInterfaceLayout.fromSlots(19,55,145,181,79,151)
                :MarketInterfaceLayout.fromSlots(36,36,164,164,47,127);
        int stockWidth=MarketInterfaceLayout.STOCK_WIDTH;
        int height=MarketInterfaceLayout.BUTTON_HEIGHT;
        equal(l.inputCenter(),l.lessX()+stockWidth/2,"minus is centered under the input slots");
        equal(l.outputCenter(),l.moreX()+stockWidth/2,"plus is centered under the output slots");
        equal(MarketInterfaceLayout.WIDTH,l.inputCenter()+l.outputCenter(),"mirrored stock controls");
        equal(l.sellX(),MarketInterfaceLayout.WIDTH-l.buyX()-MarketInterfaceLayout.TOGGLE_WIDTH,"equal toggle side margins");
        equal(4,l.toggleY()-l.stockY()-height,"unobstructed even stock-to-toggle gap");
        int hintY=l.hintY(9);
        int upper=hintY-l.toggleY()-height,lower=l.inventoryTop()-hintY-9;
        check(upper>=3&&lower>=3,"prompt has visual clearance from both controls and inventory");
        check(Math.abs(upper-lower)<=1,"prompt is centered within its own strip");
    }

    private static int advanced(int target, int command) {
        return MarketSlotLayout.nextStock(target, 1, 64, true, command);
    }

    public static void main(String[] args) {
        layout(false);
        layout(true);
        controls(false);
        controls(true);
        equal(576, MarketSlotLayout.orderQuantity(576, 576, 1, 64, true), "entire advanced refill in one order");
        equal(576, MarketSlotLayout.orderQuantity(576, 576, 9, 64, true), "advanced refill is an exact bundle multiple");
        equal(64, MarketSlotLayout.orderQuantity(576, 576, 1, 64, false), "basic remains one stack");
        equal(144, MarketSlotLayout.orderQuantity(576, 576, 1, 16, true), "nine sixteen-item stacks");
        equal(9, MarketSlotLayout.orderQuantity(576, 576, 1, 1, true), "nine unstackable items");
        equal(243, MarketSlotLayout.orderQuantity(320, 250, 9, 64, true), "batch respects room and whole bundles");
        equal(0, MarketSlotLayout.orderQuantity(64, 3, 9, 64, true), "never buys a partial bundle");
        equal(576, MarketSlotLayout.affordableQuantity(576, 9, java.math.BigInteger.valueOf(75), java.math.BigInteger.valueOf(4800)), "full budget");
        equal(567, MarketSlotLayout.affordableQuantity(576, 9, java.math.BigInteger.valueOf(75), java.math.BigInteger.valueOf(4799)), "partial budget selects whole bundles");
        equal(0, MarketSlotLayout.affordableQuantity(576, 9, java.math.BigInteger.valueOf(75), java.math.BigInteger.valueOf(74)), "less than one bundle");

        int n = 1;
        for (int expected = 64; expected <= 576; expected += 64) {
            n = advanced(n, SHIFT_MORE);
            equal(expected, n, "ascending stack steps");
        }
        equal(576, advanced(n, SHIFT_MORE), "upper stop");
        for (int expected = 512; expected >= 64; expected -= 64) {
            n = advanced(n, SHIFT_LESS);
            equal(expected, n, "descending stack steps");
        }
        equal(1, advanced(n, SHIFT_LESS), "64 -> 1");
        equal(1, advanced(1, SHIFT_LESS), "lower stop");
        equal(139, advanced(75, SHIFT_MORE), "off-grid value must add exactly 64");
        equal(11, advanced(75, SHIFT_LESS), "off-grid value must subtract exactly 64");

        for (int stack : new int[]{1, 16, 64}) {
            for (boolean extended : new boolean[]{false, true}) {
                int cap = (extended ? 9 : 1) * stack;
                equal(cap, MarketSlotLayout.limit(stack, extended), "stock capacity for stack " + stack);
                for (int t = 1; t <= cap; t++) {
                    // Ordinary button presses move one item with unit-sized purchases.
                    equal(Math.min(cap, t + 1), MarketSlotLayout.nextStock(t, 1, stack, extended, MORE), "ordinary plus at " + t);
                    equal(Math.max(1, t - 1), MarketSlotLayout.nextStock(t, 1, stack, extended, LESS), "ordinary minus at " + t);
                    // Shift uses a fixed 64-item step in the advanced block, not a bundle/stack-sized step.
                    int up = extended ? Math.min(cap, t == 1 ? 64 : t + 64) : cap;
                    int down = extended ? Math.max(1, t - 64) : 1;
                    for (int bundle : new int[]{1, 4}) {
                        equal(up, MarketSlotLayout.nextStock(t, bundle, stack, extended, SHIFT_MORE), "shift plus at " + t);
                        equal(down, MarketSlotLayout.nextStock(t, bundle, stack, extended, SHIFT_LESS), "shift minus at " + t);
                    }
                }
                if (stack >= 16) {
                    equal(8, MarketSlotLayout.nextStock(6, 4, stack, extended, MORE), "ordinary plus to next bundle");
                    equal(4, MarketSlotLayout.nextStock(6, 4, stack, extended, LESS), "ordinary minus to previous bundle");
                }
            }
        }
        System.out.println("Verified market slot roles, sample isolation, stock capacities and normal/Shift controls for both variants.");
    }
}

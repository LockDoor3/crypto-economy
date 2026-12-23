package com.sss.cryptoeconomy.realty;

/** Receipt status drives the order-detail refund caption, never a guess about a transfer. */
public final class RealtyRefundLabelTest {
    public static void main(String[] args) {
        for (String end : new String[] {"cancelled", "completed_partial"})
            if (!RealtyOrdersScreen.hasSettledRefund(end)) throw new AssertionError("Not labeled refunded: " + end);
        for (String other : new String[] {"refund_pending", "waiting_materials", "in_progress", "completed", ""})
            if (RealtyOrdersScreen.hasSettledRefund(other)) throw new AssertionError("Labeled refunded: " + other);
    }
}

package com.sss.gambling;

import java.math.BigInteger;
import net.minecraft.nbt.CompoundTag;

/** Read-only with respect to the wallet: only repairs optional nonnegative player statistics.
 * Preserve the original NBT once, then accumulate new confirmed events from a known lower bound. */
final class GamblingStatCounters {
    static final String INVALID = "invalidCounters";
    private GamblingStatCounters() {}
    static BigInteger read(CompoundTag tag, String key) {
        var original = tag.get(key);
        if (original == null) return BigInteger.ZERO;
        String stored = tag.getStringOr(key, "");
        try {
            BigInteger n = new BigInteger(stored);
            if (n.signum() >= 0) return n;
        } catch (NumberFormatException ignored) {
            // A damaged display counter says nothing about the authoritative receipt.
        }
        var quarantine = tag.getCompoundOrEmpty(INVALID);
        if (!quarantine.contains(key)) quarantine.put(key, original.copy());
        tag.put(INVALID, quarantine);
        tag.putBoolean("partialTotals", true);
        tag.putString(key, "0");
        return BigInteger.ZERO;
    }
}

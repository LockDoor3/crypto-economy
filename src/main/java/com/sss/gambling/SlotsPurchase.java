package com.sss.gambling;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

record SlotsPurchase(int offer, long wager, UUID source, boolean repeat, long expires) {
    static boolean hasSummary(CompoundTag state) {
        return state.hasUUID("id") && !state.getBoolean("active") && !state.getBoolean("ack")
            && (state.getBoolean("maxWin") || state.getInt("completed") >= SlotsRules.BONUS);
    }

    static int repeatOffer(CompoundTag previous) {
        int offer = previous.getInt("buy");
        return hasSummary(previous) && offer > 0 && offer <= SlotsRules.BUYS.size() ? offer : 0;
    }

    static SlotsPurchase quote(CompoundTag previous, long now, long wager, int offer, boolean repeat) {
        if (previous.getBoolean("active") || offer < 1 || offer > SlotsRules.BUYS.size()) return null;
        if (repeat ? repeatOffer(previous) != offer || previous.getLong("wager") != wager : hasSummary(previous)) return null;
        return new SlotsPurchase(offer, wager, id(previous), repeat, now + 60_000);
    }

    boolean confirms(CompoundTag previous, long now, long offerWager, int offerCode) {
        return expires >= now && wager == offerWager && offer == offerCode
            && Objects.equals(source, id(previous))
            && (repeat ? repeatOffer(previous) == offer : !hasSummary(previous));
    }

    private static UUID id(CompoundTag state) { return state.hasUUID("id") ? state.getUUID("id") : null; }
}

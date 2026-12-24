package com.sss.gambling;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

record SlotsPurchase(int offer, long wager, UUID source, boolean repeat, long expires) {
    static boolean hasSummary(CompoundTag state) {
        return com.sss.cryptoeconomy.PortNbt.hasUuid(state,"id") && !state.getBooleanOr("active", false) && !state.getBooleanOr("ack", false)
            && (state.getBooleanOr("maxWin", false) || state.getIntOr("completed", 0) >= SlotsRules.BONUS);
    }

    static int repeatOffer(CompoundTag previous) {
        int offer = previous.getIntOr("buy", 0);
        return hasSummary(previous) && offer > 0 && offer <= SlotsRules.BUYS.size() ? offer : 0;
    }

    static SlotsPurchase quote(CompoundTag previous, long now, long wager, int offer, boolean repeat) {
        if (previous.getBooleanOr("active", false) || offer < 1 || offer > SlotsRules.BUYS.size()) return null;
        if (repeat ? repeatOffer(previous) != offer || previous.getLongOr("wager", 0L) != wager : hasSummary(previous)) return null;
        return new SlotsPurchase(offer, wager, id(previous), repeat, now + 60_000);
    }

    boolean confirms(CompoundTag previous, long now, long offerWager, int offerCode) {
        return expires >= now && wager == offerWager && offer == offerCode
            && Objects.equals(source, id(previous))
            && (repeat ? repeatOffer(previous) == offer : !hasSummary(previous));
    }

    private static UUID id(CompoundTag state) { return com.sss.cryptoeconomy.PortNbt.hasUuid(state,"id") ? com.sss.cryptoeconomy.PortNbt.uuid(state,"id") : null; }
}

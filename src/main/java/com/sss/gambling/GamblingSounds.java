package com.sss.gambling;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;

final class GamblingSounds {
    private static final long BIG_WIN_MULTIPLIER = 50;
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, GamblingApp.LEGACY_ID);
    static final DeferredHolder<SoundEvent, SoundEvent> WIN = register("win");
    static final DeferredHolder<SoundEvent, SoundEvent> LOSE = register("lose");
    static final DeferredHolder<SoundEvent, SoundEvent> SPIN = register("spin");
    static final DeferredHolder<SoundEvent, SoundEvent> WIN_X50 = register("win_x50");
    static final DeferredHolder<SoundEvent, SoundEvent> LOTTERY_SCRATCH = register("lottery_scratch");
    static final DeferredHolder<SoundEvent, SoundEvent> LOTTERY_PURCHASE = register("lottery_purchase");
    static final DeferredHolder<SoundEvent, SoundEvent> LOTTERY_REVEAL = register("lottery_reveal");
    static final DeferredHolder<SoundEvent, SoundEvent> LOTTERY_MULTIPLIER = register("lottery_multiplier");
    static final DeferredHolder<SoundEvent, SoundEvent> LOTTERY_TNT = register("lottery_tnt");
    static final DeferredHolder<SoundEvent, SoundEvent> LOTTERY_HEART = register("lottery_heart");
    static final DeferredHolder<SoundEvent, SoundEvent> LOTTERY_MATCH = register("lottery_match");
    static final DeferredHolder<SoundEvent, SoundEvent> LOTTERY_MAX_WIN = register("lottery_max_win");

    static DeferredHolder<SoundEvent, SoundEvent> result(long wager, long payout) {
        if (wager <= 0 || payout == wager) return null;
        if (payout < wager) return LOSE;
        return isBigWin(wager, payout) ? WIN_X50 : WIN;
    }

    static boolean isBigWin(long wager, long payout) {
        return wager > 0 && payout / wager >= BIG_WIN_MULTIPLIER;
    }

    static void register(IEventBus bus) { SOUNDS.register(bus); }

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(GamblingApp.LEGACY_ID, name)));
    }
}


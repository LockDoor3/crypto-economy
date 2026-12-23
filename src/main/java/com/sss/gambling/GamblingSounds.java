package com.sss.gambling;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

final class GamblingSounds {
    private static final long BIG_WIN_MULTIPLIER = 50;
    private static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, GamblingApp.LEGACY_ID);
    static final RegistryObject<SoundEvent> WIN = register("win");
    static final RegistryObject<SoundEvent> LOSE = register("lose");
    static final RegistryObject<SoundEvent> SPIN = register("spin");
    static final RegistryObject<SoundEvent> WIN_X50 = register("win_x50");
    static final RegistryObject<SoundEvent> LOTTERY_SCRATCH = register("lottery_scratch");
    static final RegistryObject<SoundEvent> LOTTERY_PURCHASE = register("lottery_purchase");
    static final RegistryObject<SoundEvent> LOTTERY_REVEAL = register("lottery_reveal");
    static final RegistryObject<SoundEvent> LOTTERY_MULTIPLIER = register("lottery_multiplier");
    static final RegistryObject<SoundEvent> LOTTERY_TNT = register("lottery_tnt");
    static final RegistryObject<SoundEvent> LOTTERY_HEART = register("lottery_heart");
    static final RegistryObject<SoundEvent> LOTTERY_MATCH = register("lottery_match");
    static final RegistryObject<SoundEvent> LOTTERY_MAX_WIN = register("lottery_max_win");

    static RegistryObject<SoundEvent> result(long wager, long payout) {
        if (wager <= 0 || payout == wager) return null;
        if (payout < wager) return LOSE;
        return isBigWin(wager, payout) ? WIN_X50 : WIN;
    }

    static boolean isBigWin(long wager, long payout) {
        return wager > 0 && payout / wager >= BIG_WIN_MULTIPLIER;
    }

    static void register(IEventBus bus) { SOUNDS.register(bus); }

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(GamblingApp.LEGACY_ID, name)));
    }
}


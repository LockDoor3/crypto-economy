package com.sss.gambling;

import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

import static com.sss.gambling.GamblingNetwork.MINES;
import static com.sss.gambling.GamblingNetwork.ROULETTE;

public final class RouletteResultTest {
    private static final UUID ROUND = new UUID(7, 37);

    public static void main(String[] args) {
        for (int choice = 0; choice < GamblingRules.ROULETTE_CHOICES; choice++) {
            var result = GamblingNetwork.Result.roulette(ROUND, 1000, 0, 12, choice);
            var nbt = new CompoundTag();
            nbt.putInt("game", ROULETTE);
            result.storeRouletteChoice(nbt);
            check(GamblingNetwork.Result.loadRouletteChoice(nbt.copy()) == choice, "Saved choice " + choice);
            roundTrip(result);
        }
        var legacy = new GamblingNetwork.Result(ROUND, ROULETTE, 1000, 2200, 7);
        var oldTag = new CompoundTag();
        oldTag.putInt("game", ROULETTE);
        oldTag.putInt("choice", 0); // No guessing from a legacy, non-versioned selector.
        legacy.storeRouletteChoice(oldTag);
        check(!oldTag.contains("rouletteChoice")
                && GamblingNetwork.Result.loadRouletteChoice(oldTag) == -1, "Legacy choice remains unknown");
        oldTag.putString("rouletteChoice", "0");
        check(GamblingNetwork.Result.loadRouletteChoice(oldTag) == -1, "Wrong NBT type");
        oldTag.putInt("rouletteChoice", 99);
        check(GamblingNetwork.Result.loadRouletteChoice(oldTag) == -1, "Out-of-bounds NBT value");
        oldTag.putInt("rouletteChoice", 1);
        oldTag.putInt("game", MINES);
        check(GamblingNetwork.Result.loadRouletteChoice(oldTag) == -1, "Other game must not read roulette data");

        var unrelated = new GamblingNetwork.Result(ROUND, MINES, 1000, 0, 3, 1350, 22, -1, 0);
        check(unrelated.rouletteChoice() == -1, "Non-roulette Result");
        var malformed = GamblingNetwork.Result.roulette(ROUND, 1000, 0, 11, 99);
        check(malformed.rouletteChoice() == -1, "Bad roulette ID");
        roundTrip(legacy);
        roundTrip(unrelated);
        roundTrip(malformed);
    }

    private static void roundTrip(GamblingNetwork.Result result) {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            result.write(buffer);
            buffer.writeByte(7);
            check(result.equals(GamblingNetwork.Result.read(buffer))
                    && buffer.readUnsignedByte() == 7 && !buffer.isReadable(), "Result wire round trip: " + result);
        } finally {
            buffer.release();
        }
    }

    private static void check(boolean value, String test) {
        if (!value) throw new AssertionError(test);
    }
}


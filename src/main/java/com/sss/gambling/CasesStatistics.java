package com.sss.gambling;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

record CasesStatistics(long rounds, int best, long biggestPayout, List<Long> drops,
                       List<DifficultyTotals> difficulties, boolean partial) {
    private static final String KEY = "casesDetails";
    private static final int ITEMS = CasesRules.ITEM_COUNT;

    record DifficultyTotals(long rounds, BigInteger wagered, BigInteger paid, int best) {}

    static CompoundTag load(CompoundTag games, ListTag history) {
        var cases = games.getCompound(Integer.toString(GamblingNetwork.CASES));
        if (cases.contains(KEY, Tag.TAG_COMPOUND)) return cases.getCompound(KEY);
        var details = new CompoundTag();
        var seen = new HashSet<UUID>();
        for (Tag tag : history) {
            var entry = (CompoundTag) tag;
            if (entry.getInt("game") == GamblingNetwork.CASES && entry.contains("detail", Tag.TAG_INT)
                    && (!entry.hasUUID("id") || seen.add(entry.getUUID("id")))) {
                add(details, entry.getInt("detail"), entry.getLong("wager"), entry.getLong("payout"));
            }
        }
        details.putBoolean("partial", games.getBoolean("partial") || details.getLong("rounds") < cases.getLong("rounds"));
        cases.put(KEY, details);
        games.put(Integer.toString(GamblingNetwork.CASES), cases);
        return details;
    }

    static void add(CompoundTag stats, int detail, long wager, long payout) {
        if (!CasesRules.Outcome.validDetail(detail) || wager <= 0 || payout < 0) return;
        var outcome = CasesRules.Outcome.decode(detail);
        String drop = "drop" + outcome.item();
        stats.putLong(drop, stats.getLong(drop) + 1);
        stats.putLong("rounds", stats.getLong("rounds") + 1);
        stats.putLong("biggest", Math.max(stats.getLong("biggest"), payout));
        stats.putInt("best", Math.max(stats.getInt("best"), outcome.multiplier()));
        String key = outcome.difficulty().name();
        var difficulty = stats.getCompound(key);
        difficulty.putLong("rounds", difficulty.getLong("rounds") + 1);
        difficulty.putString("wagered", amount(difficulty, "wagered").add(BigInteger.valueOf(wager)).toString());
        difficulty.putString("paid", amount(difficulty, "paid").add(BigInteger.valueOf(payout)).toString());
        difficulty.putInt("best", Math.max(difficulty.getInt("best"), outcome.multiplier()));
        stats.put(key, difficulty);
    }

    static CasesStatistics snapshot(CompoundTag stats) {
        var drops = new ArrayList<Long>(ITEMS);
        for (int i = 0; i < ITEMS; i++) drops.add(stats.getLong("drop" + i));
        var difficulties = new ArrayList<DifficultyTotals>();
        boolean incomplete = false;
        for (var entry : CasesRules.Difficulty.ALL) {
            var totals = stats.getCompound(entry.name());
            difficulties.add(new DifficultyTotals(totals.getLong("rounds"), amount(totals, "wagered"),
                    amount(totals, "paid"), totals.getInt("best")));
            incomplete |= totals.contains(GamblingStatCounters.INVALID);
        }
        return new CasesStatistics(stats.getLong("rounds"), stats.getInt("best"), stats.getLong("biggest"),
                List.copyOf(drops), List.copyOf(difficulties), incomplete || stats.getBoolean("partial"));
    }

    private static BigInteger amount(CompoundTag tag, String key) {
        return GamblingStatCounters.read(tag, key);
    }

    void write(FriendlyByteBuf b) {
        b.writeLong(rounds).writeInt(best).writeLong(biggestPayout).writeBoolean(partial);
        for (long drop : drops) b.writeLong(drop);
        for (var totals : difficulties) {
            b.writeLong(totals.rounds).writeInt(totals.best);
            b.writeUtf(totals.wagered.toString(), GamblingNetwork.EMC_DECIMAL_LENGTH);
            b.writeUtf(totals.paid.toString(), GamblingNetwork.EMC_DECIMAL_LENGTH);
        }
    }

    static CasesStatistics read(FriendlyByteBuf b) {
        long rounds = b.readLong();
        int best = b.readInt();
        long biggest = b.readLong();
        boolean partial = b.readBoolean();
        var drops = new ArrayList<Long>(ITEMS);
        for (int i = 0; i < ITEMS; i++) drops.add(b.readLong());
        var difficulties = new ArrayList<DifficultyTotals>();
        for (var ignored : CasesRules.Difficulty.ALL) {
            long opened = b.readLong();
            int multiplier = b.readInt();
            var wagered = new BigInteger(b.readUtf(GamblingNetwork.EMC_DECIMAL_LENGTH));
            var paid = new BigInteger(b.readUtf(GamblingNetwork.EMC_DECIMAL_LENGTH));
            difficulties.add(new DifficultyTotals(opened, wagered, paid, multiplier));
        }
        return new CasesStatistics(rounds, best, biggest, List.copyOf(drops), List.copyOf(difficulties), partial);
    }
}

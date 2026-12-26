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
        var cases = games.getCompoundOrEmpty(Integer.toString(GamblingNetwork.CASES));
        if (com.sss.cryptoeconomy.PortNbt.contains(cases,KEY, Tag.TAG_COMPOUND)) return cases.getCompoundOrEmpty(KEY);
        var details = new CompoundTag();
        var seen = new HashSet<UUID>();
        for (Tag tag : history) {
            var entry = (CompoundTag) tag;
            if (entry.getIntOr("game", 0) == GamblingNetwork.CASES && com.sss.cryptoeconomy.PortNbt.contains(entry,"detail", Tag.TAG_INT)
                    && (!com.sss.cryptoeconomy.PortNbt.hasUuid(entry,"id") || seen.add(com.sss.cryptoeconomy.PortNbt.uuid(entry,"id")))) {
                add(details, entry.getIntOr("detail", 0), entry.getLongOr("wager", 0L), entry.getLongOr("payout", 0L));
            }
        }
        details.putBoolean("partial", games.getBooleanOr("partial", false) || details.getLongOr("rounds", 0L) < cases.getLongOr("rounds", 0L));
        cases.put(KEY, details);
        games.put(Integer.toString(GamblingNetwork.CASES), cases);
        return details;
    }

    static void add(CompoundTag stats, int detail, long wager, long payout) {
        if (!CasesRules.Outcome.validDetail(detail) || wager <= 0 || payout < 0) return;
        var outcome = CasesRules.Outcome.decode(detail);
        String drop = "drop" + outcome.item();
        stats.putLong(drop, stats.getLongOr(drop, 0L) + 1);
        stats.putLong("rounds", stats.getLongOr("rounds", 0L) + 1);
        stats.putLong("biggest", Math.max(stats.getLongOr("biggest", 0L), payout));
        stats.putInt("best", Math.max(stats.getIntOr("best", 0), outcome.multiplier()));
        String key = outcome.difficulty().name();
        var difficulty = stats.getCompoundOrEmpty(key);
        difficulty.putLong("rounds", difficulty.getLongOr("rounds", 0L) + 1);
        difficulty.putString("wagered", amount(difficulty, "wagered").add(BigInteger.valueOf(wager)).toString());
        difficulty.putString("paid", amount(difficulty, "paid").add(BigInteger.valueOf(payout)).toString());
        difficulty.putInt("best", Math.max(difficulty.getIntOr("best", 0), outcome.multiplier()));
        stats.put(key, difficulty);
    }

    static CasesStatistics snapshot(CompoundTag stats) {
        var drops = new ArrayList<Long>(ITEMS);
        for (int i = 0; i < ITEMS; i++) drops.add(stats.getLongOr("drop" + i, 0L));
        var difficulties = new ArrayList<DifficultyTotals>();
        boolean incomplete = false;
        for (var entry : CasesRules.Difficulty.ALL) {
            var totals = stats.getCompoundOrEmpty(entry.name());
            difficulties.add(new DifficultyTotals(totals.getLongOr("rounds", 0L), amount(totals, "wagered"),
                    amount(totals, "paid"), totals.getIntOr("best", 0)));
            incomplete |= totals.contains(GamblingStatCounters.INVALID);
        }
        return new CasesStatistics(stats.getLongOr("rounds", 0L), stats.getIntOr("best", 0), stats.getLongOr("biggest", 0L),
                List.copyOf(drops), List.copyOf(difficulties), incomplete || stats.getBooleanOr("partial", false));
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

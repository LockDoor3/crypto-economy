package com.sss.gambling;

import java.math.BigInteger;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

final class PlinkoState {
    static final String KEY = "plinko";

    static CompoundTag data(CompoundTag player) {
        if (!player.contains(KEY, Tag.TAG_COMPOUND)) player.put(KEY, new CompoundTag());
        return player.getCompound(KEY);
    }

    /** Non-creating server-tick read. Invalid and empty queues are idle, just as getList(COMPOUND) reports. */
    static CompoundTag playing(CompoundTag player) {
        if (!(player.get(KEY) instanceof CompoundTag state)) return null;
        return state.get("active") instanceof ListTag queue && !queue.isEmpty() && queue.getElementType() == Tag.TAG_COMPOUND ? state : null;
    }

    static ListTag active(CompoundTag state) { return state.getList("active", Tag.TAG_COMPOUND); }
    static ListTag history(CompoundTag state) { return state.getList("history", Tag.TAG_COMPOUND); }
    static boolean mass(CompoundTag round) { return round.getBoolean("mass"); }
    static long ends(CompoundTag round) { return round.getLong("due"); }

    static boolean hasDueRound(CompoundTag state, long now) {
        ListTag active = active(state);
        for (int i = 0; i < active.size(); i++) {
            if (ends(active.getCompound(i)) <= now) return true;
        }
        return false;
    }

    static boolean canStart(CompoundTag state, long now, long stake, int rows, int difficulty, boolean mass) {
        ListTag active = active(state);
        if (now < state.getLong("started") + PlinkoRules.INTERVAL_MS) return false;
        if (active.isEmpty()) return true;
        CompoundTag first = active.getCompound(0);
        return !mass && !mass(first) && active.size() < PlinkoRules.SINGLE_LIMIT
                && first.getLong("stake") == stake && first.getInt("rows") == rows
                && first.getInt("difficulty") == difficulty;
    }

    static CompoundTag create(long now, long stake, int rows, int difficulty, boolean mass, RandomGenerator rng) {
        var round = new CompoundTag();
        round.putUUID("id", UUID.randomUUID());
        round.putLong("started", now);
        round.putLong("stake", stake);
        round.putLong("cost", PlinkoRules.cost(stake, mass));
        round.putInt("rows", rows);
        round.putInt("difficulty", difficulty);
        round.putBoolean("mass", mass);
        int[] paths = new int[mass ? PlinkoRules.MASS_BALLS : 1];
        int[] multipliers = new int[paths.length];
        long payout = 0;
        for (int i = 0; i < paths.length; i++) {
            paths[i] = PlinkoRules.trajectory(rows, rng);
            multipliers[i] = PlinkoRules.units(rows, difficulty, PlinkoRules.slot(paths[i]));
            payout = Math.addExact(payout, PlinkoRules.payout(stake, multipliers[i]));
        }
        round.putIntArray("paths", paths);
        round.putIntArray("multipliers", multipliers);
        round.putLong("payout", payout);
        round.putLong("due", now + PlinkoRules.duration(rows) + (paths.length - 1) * PlinkoRules.STAGGER_MS);
        return round;
    }

    static void start(CompoundTag state, CompoundTag round) {
        ListTag active = active(state);
        active.add(round);
        state.put("active", active);
        state.putLong("started", round.getLong("started"));
    }

    static boolean settle(CompoundTag state, long now, Consumer<CompoundTag> credit) {
        return settle(state, now, credit, false);
    }

    static boolean settleOne(CompoundTag state, long now, Consumer<CompoundTag> credit) {
        return settle(state, now, credit, true);
    }

    private static boolean settle(CompoundTag state, long now, Consumer<CompoundTag> credit, boolean one) {
        ListTag active = active(state), history = history(state);
        boolean changed = false;
        for (int i = 0; i < active.size();) {
            CompoundTag round = active.getCompound(i);
            if (ends(round) > now) { i++; continue; }
            active.remove(i);
            changed = true; // Persist cleanup even if a completed round was already recorded.
            if (find(history, round.getUUID("id")) != null) { if (one) break; else continue; }
            round.putLong("completed", now);
            credit.accept(round);
            tally(state, round);
            history.add(0, round);
            if (history.size() > GamblingNetwork.HISTORY_PER_GAME) history.remove(history.size() - 1);
            if (one) break;
        }
        if (changed) state.put("history", history);
        return changed;
    }

    static CompoundTag find(ListTag history, UUID id) {
        for (int i = 0; i < history.size(); i++) {
            CompoundTag round = history.getCompound(i);
            if (round.hasUUID("id") && round.getUUID("id").equals(id)) return round;
        }
        return null;
    }

    static BigInteger reserved(CompoundTag state) {
        BigInteger amount = BigInteger.ZERO;
        for (Tag round : active(state)) amount = amount.add(BigInteger.valueOf(((CompoundTag) round).getLong("payout")));
        return amount;
    }

    private static void tally(CompoundTag state, CompoundTag round) {
        boolean mass = mass(round);
        CompoundTag stats = state.getCompound("stats");
        stats.putLong("balls", stats.getLong("balls") + (mass ? PlinkoRules.MASS_BALLS : 1));
        String type = mass ? "mass" : "single";
        stats.putLong(type, stats.getLong(type) + 1);
        for (int units : round.getIntArray("multipliers")) stats.putInt("bestBall", Math.max(stats.getInt("bestBall"), units));
        long paid = round.getLong("payout"), cost = round.getLong("cost");
        if (mass && (stats.getLong("bestCost") == 0 || BigInteger.valueOf(paid).multiply(BigInteger.valueOf(stats.getLong("bestCost")))
                .compareTo(BigInteger.valueOf(stats.getLong("bestPaid")).multiply(BigInteger.valueOf(cost))) > 0)) {
            stats.putLong("bestPaid", paid);
            stats.putLong("bestCost", cost);
        }
        stats.putLong("max", Math.max(stats.getLong("max"), paid));
        state.put("stats", stats);
    }

    /** Only after payment, after the last in-flight round; never on cleanup or partial batches. */
    static boolean finishesPaidSeries(CompoundTag state, int settledRounds) {
        return settledRounds > 0 && active(state).isEmpty();
    }

    private PlinkoState() {}
}

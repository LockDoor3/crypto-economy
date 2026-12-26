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
        if (!com.sss.cryptoeconomy.PortNbt.contains(player,KEY, Tag.TAG_COMPOUND)) player.put(KEY, new CompoundTag());
        return player.getCompoundOrEmpty(KEY);
    }

    /** Non-creating server-tick read. Invalid and empty queues are idle, just as getList(COMPOUND) reports. */
    static CompoundTag playing(CompoundTag player) {
        if (!(player.get(KEY) instanceof CompoundTag state)) return null;
        return state.get("active") instanceof ListTag queue && !queue.isEmpty() && com.sss.cryptoeconomy.PortNbt.listOf(queue,Tag.TAG_COMPOUND) ? state : null;
    }

    static ListTag active(CompoundTag state) { return com.sss.cryptoeconomy.PortNbt.list(state,"active", Tag.TAG_COMPOUND); }
    static ListTag history(CompoundTag state) { return com.sss.cryptoeconomy.PortNbt.list(state,"history", Tag.TAG_COMPOUND); }
    static boolean mass(CompoundTag round) { return round.getBooleanOr("mass", false); }
    static long ends(CompoundTag round) { return round.getLongOr("due", 0L); }

    static boolean hasDueRound(CompoundTag state, long now) {
        ListTag active = active(state);
        for (int i = 0; i < active.size(); i++) {
            if (ends(active.getCompoundOrEmpty(i)) <= now) return true;
        }
        return false;
    }

    static boolean canStart(CompoundTag state, long now, long stake, int rows, int difficulty, boolean mass) {
        ListTag active = active(state);
        if (now < state.getLongOr("started", 0L) + PlinkoRules.INTERVAL_MS) return false;
        if (active.isEmpty()) return true;
        CompoundTag first = active.getCompoundOrEmpty(0);
        return !mass && !mass(first) && active.size() < PlinkoRules.SINGLE_LIMIT
                && first.getLongOr("stake", 0L) == stake && first.getIntOr("rows", 0) == rows
                && first.getIntOr("difficulty", 0) == difficulty;
    }

    static CompoundTag create(long now, long stake, int rows, int difficulty, boolean mass, RandomGenerator rng) {
        var round = new CompoundTag();
        com.sss.cryptoeconomy.PortNbt.putUuid(round,"id", UUID.randomUUID());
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
        state.putLong("started", round.getLongOr("started", 0L));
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
            CompoundTag round = active.getCompoundOrEmpty(i);
            if (ends(round) > now) { i++; continue; }
            active.remove(i);
            changed = true; // Persist cleanup even if a completed round was already recorded.
            if (find(history, com.sss.cryptoeconomy.PortNbt.uuid(round,"id")) != null) { if (one) break; else continue; }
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
            CompoundTag round = history.getCompoundOrEmpty(i);
            if (com.sss.cryptoeconomy.PortNbt.hasUuid(round,"id") && com.sss.cryptoeconomy.PortNbt.uuid(round,"id").equals(id)) return round;
        }
        return null;
    }

    static BigInteger reserved(CompoundTag state) {
        BigInteger amount = BigInteger.ZERO;
        for (Tag round : active(state)) amount = amount.add(BigInteger.valueOf(((CompoundTag) round).getLongOr("payout", 0L)));
        return amount;
    }

    private static void tally(CompoundTag state, CompoundTag round) {
        boolean mass = mass(round);
        CompoundTag stats = state.getCompoundOrEmpty("stats");
        stats.putLong("balls", stats.getLongOr("balls", 0L) + (mass ? PlinkoRules.MASS_BALLS : 1));
        String type = mass ? "mass" : "single";
        stats.putLong(type, stats.getLongOr(type, 0L) + 1);
        for (int units : com.sss.cryptoeconomy.PortNbt.intArray(round,"multipliers")) stats.putInt("bestBall", Math.max(stats.getIntOr("bestBall", 0), units));
        long paid = round.getLongOr("payout", 0L), cost = round.getLongOr("cost", 0L);
        if (mass && (stats.getLongOr("bestCost", 0L) == 0 || BigInteger.valueOf(paid).multiply(BigInteger.valueOf(stats.getLongOr("bestCost", 0L)))
                .compareTo(BigInteger.valueOf(stats.getLongOr("bestPaid", 0L)).multiply(BigInteger.valueOf(cost))) > 0)) {
            stats.putLong("bestPaid", paid);
            stats.putLong("bestCost", cost);
        }
        stats.putLong("max", Math.max(stats.getLongOr("max", 0L), paid));
        state.put("stats", stats);
    }

    /** Only after payment, after the last in-flight round; never on cleanup or partial batches. */
    static boolean finishesPaidSeries(CompoundTag state, int settledRounds) {
        return settledRounds > 0 && active(state).isEmpty();
    }

    private PlinkoState() {}
}

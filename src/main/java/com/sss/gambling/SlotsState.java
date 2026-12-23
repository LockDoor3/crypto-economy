package com.sss.gambling;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

final class SlotsState {
    static final String STATE = "slots", STATS = "slotsStats";
    static final String[] COUNTERS = {"rounds", "spins", "free", "cascades", "bonus", "super", "bought", "second", "max"};

    static boolean canAdvance(CompoundTag previous, boolean starting) {
        boolean active = previous.getBoolean("active");
        return starting ? !active : active && previous.hasUUID("id");
    }

    static boolean record(CompoundTag player, CompoundTag next) {
        var previous = player.getCompound(STATE);
        boolean sameRound = previous.hasUUID("id") && previous.getUUID("id").equals(next.getUUID("id"));
        if (sameRound) {
            if (!previous.getBoolean("active") || next.getInt("spins") != previous.getInt("spins") + 1) return false;
        } else {
            int spin = next.getInt("spins");
            boolean purchase = spin == 0 && next.getInt("buy") > 0 && next.getBoolean("active")
                    && next.getInt("remaining") > 0 && next.getLong("payout") == 0;
            if (previous.getBoolean("active") || spin != 1 && !purchase) return false;
        }
        player.put(STATE, next);
        return true;
    }

    static SlotsRules.Round load(CompoundTag tag) {
        var round = new SlotsRules.Round(tag.getLong("wager"), tag.getLong("spent"), board(tag), 0);
        round.payout = tag.getLong("payout");
        round.bonusStart = tag.getLong("bonusStart");
        round.mode = tag.getInt("mode");
        round.remaining = tag.getInt("remaining");
        round.completed = tag.getInt("completed");
        round.second = tag.getInt("second");
        round.grantedBonus = tag.getInt("granted");
        round.spins = tag.getInt("spins");
        round.free = tag.getInt("free");
        round.cascades = tag.getInt("cascades");
        round.bonuses = tag.getInt("bonus");
        round.supers = tag.getInt("super");
        round.superMultiplier = superMultiplier(tag);
        round.totems = tag.getInt("totems");
        round.buy = tag.getInt("buy");
        return round;
    }

    static int superMultiplier(CompoundTag tag) {
        if (tag.getInt("mode") != SlotsRules.SUPER) return 1;
        // An older journal only has the effective sum. Carry it forward without replaying paid steps.
        int saved = tag.contains("superMultiplier", Tag.TAG_INT) ? tag.getInt("superMultiplier") : tag.getInt("coins");
        return Math.max(1, Math.min(SlotsRules.SUPER_MULTIPLIER_CAP, saved));
    }

    static CompoundTag save(UUID id, SlotsRules.Round round, SlotsRules.Spin spin) {
        var tag = new CompoundTag();
        tag.putUUID("id", id);
        tag.putLong("wager", round.wager);
        tag.putLong("spent", round.spent);
        tag.putLong("payout", round.payout);
        tag.putLong("bonusStart", round.bonusStart);
        tag.putInt("mode", round.mode);
        tag.putInt("previousMode", spin.previousMode());
        tag.putInt("remaining", round.remaining);
        tag.putInt("completed", round.completed);
        tag.putInt("second", round.second);
        tag.putInt("secondAdded", spin.secondAdded());
        tag.putInt("granted", round.grantedBonus);
        tag.putInt("spins", round.spins);
        tag.putInt("free", round.free);
        tag.putInt("cascades", round.cascades);
        tag.putInt("bonus", round.bonuses);
        tag.putInt("super", round.supers);
        tag.putInt("superMultiplier", round.superMultiplier);
        tag.putInt("coins", round.superMultiplier > 1 ? round.superMultiplier : 0);
        tag.putInt("totems", round.totems);
        tag.putInt("buy", round.buy);
        tag.putIntArray("board", round.board);
        tag.putBoolean("maxWin", round.maxWin());
        tag.putBoolean("active", round.active());
        var steps = new ListTag();
        for (var stage : spin.steps()) {
            var step = new CompoundTag();
            step.putIntArray("board", stage.board());
            step.putInt("removed", stage.removed());
            step.putInt("activated", stage.activated());
            step.putInt("multiplierBefore", stage.multiplierBefore());
            step.putInt("multiplier", stage.multiplier());
            step.putLong("payout", stage.payout());
            step.putIntArray("lines", stage.wins().stream().mapToInt(SlotsRules.Win::line).toArray());
            steps.add(step);
        }
        tag.put("steps", steps);
        return tag;
    }

    static int[] board(CompoundTag tag) {
        int[] board = tag.getIntArray("board");
        return board.length == SlotsRules.CELLS ? board : SlotsRules.initialBoard();
    }

    static List<CompoundTag> steps(CompoundTag tag) {
        var list = tag.getList("steps", Tag.TAG_COMPOUND);
        var steps = new ArrayList<CompoundTag>(list.size());
        for (Tag item : list) steps.add((CompoundTag) item);
        return steps;
    }

    static void tally(CompoundTag player, SlotsRules.Round round) {
        var stats = player.getCompound(STATS);
        int[] increments = {1, round.spins, round.free, round.cascades, round.bonuses, round.supers,
                round.buy == 0 ? 0 : 1, round.totems == 0 ? 0 : 1, round.maxWin() ? 1 : 0};
        for (int i = 0; i < COUNTERS.length; i++) {
            String key = COUNTERS[i];
            stats.putLong(key, stats.getLong(key) + increments[i]);
        }
        stats.putLong("best", Math.max(stats.getLong("best"), round.multiplierHundredths()));
        stats.putLong("largest", Math.max(stats.getLong("largest"), round.payout));
        player.put(STATS, stats);
    }

    static CompoundTag snapshot(CompoundTag player) {
        var state = player.getCompound(STATE).copy();
        state.put("statistics", player.getCompound(STATS).copy());
        state.put(SlotsRankings.KEY, player.getCompound(SlotsRankings.KEY).copy());
        return state;
    }

    private SlotsState() {}
}

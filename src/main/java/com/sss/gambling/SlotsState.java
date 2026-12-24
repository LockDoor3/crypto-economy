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
        boolean active = previous.getBooleanOr("active", false);
        return starting ? !active : active && com.sss.cryptoeconomy.PortNbt.hasUuid(previous,"id");
    }

    static boolean record(CompoundTag player, CompoundTag next) {
        var previous = player.getCompoundOrEmpty(STATE);
        boolean sameRound = com.sss.cryptoeconomy.PortNbt.hasUuid(previous,"id") && com.sss.cryptoeconomy.PortNbt.uuid(previous,"id").equals(com.sss.cryptoeconomy.PortNbt.uuid(next,"id"));
        if (sameRound) {
            if (!previous.getBooleanOr("active", false) || next.getIntOr("spins", 0) != previous.getIntOr("spins", 0) + 1) return false;
        } else {
            int spin = next.getIntOr("spins", 0);
            boolean purchase = spin == 0 && next.getIntOr("buy", 0) > 0 && next.getBooleanOr("active", false)
                    && next.getIntOr("remaining", 0) > 0 && next.getLongOr("payout", 0L) == 0;
            if (previous.getBooleanOr("active", false) || spin != 1 && !purchase) return false;
        }
        player.put(STATE, next);
        return true;
    }

    static SlotsRules.Round load(CompoundTag tag) {
        var round = new SlotsRules.Round(tag.getLongOr("wager", 0L), tag.getLongOr("spent", 0L), board(tag), 0);
        round.payout = tag.getLongOr("payout", 0L);
        round.bonusStart = tag.getLongOr("bonusStart", 0L);
        round.mode = tag.getIntOr("mode", 0);
        round.remaining = tag.getIntOr("remaining", 0);
        round.completed = tag.getIntOr("completed", 0);
        round.second = tag.getIntOr("second", 0);
        round.grantedBonus = tag.getIntOr("granted", 0);
        round.spins = tag.getIntOr("spins", 0);
        round.free = tag.getIntOr("free", 0);
        round.cascades = tag.getIntOr("cascades", 0);
        round.bonuses = tag.getIntOr("bonus", 0);
        round.supers = tag.getIntOr("super", 0);
        round.superMultiplier = superMultiplier(tag);
        round.totems = tag.getIntOr("totems", 0);
        round.buy = tag.getIntOr("buy", 0);
        return round;
    }

    static int superMultiplier(CompoundTag tag) {
        if (tag.getIntOr("mode", 0) != SlotsRules.SUPER) return 1;
        // An older journal only has the effective sum. Carry it forward without replaying paid steps.
        int saved = com.sss.cryptoeconomy.PortNbt.contains(tag,"superMultiplier", Tag.TAG_INT) ? tag.getIntOr("superMultiplier", 0) : tag.getIntOr("coins", 0);
        return Math.max(1, Math.min(SlotsRules.SUPER_MULTIPLIER_CAP, saved));
    }

    static CompoundTag save(UUID id, SlotsRules.Round round, SlotsRules.Spin spin) {
        var tag = new CompoundTag();
        com.sss.cryptoeconomy.PortNbt.putUuid(tag,"id", id);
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
        int[] board = com.sss.cryptoeconomy.PortNbt.intArray(tag,"board");
        return board.length == SlotsRules.CELLS ? board : SlotsRules.initialBoard();
    }

    static List<CompoundTag> steps(CompoundTag tag) {
        var list = com.sss.cryptoeconomy.PortNbt.list(tag,"steps", Tag.TAG_COMPOUND);
        var steps = new ArrayList<CompoundTag>(list.size());
        for (Tag item : list) steps.add((CompoundTag) item);
        return steps;
    }

    static void tally(CompoundTag player, SlotsRules.Round round) {
        var stats = player.getCompoundOrEmpty(STATS);
        int[] increments = {1, round.spins, round.free, round.cascades, round.bonuses, round.supers,
                round.buy == 0 ? 0 : 1, round.totems == 0 ? 0 : 1, round.maxWin() ? 1 : 0};
        for (int i = 0; i < COUNTERS.length; i++) {
            String key = COUNTERS[i];
            stats.putLong(key, stats.getLongOr(key, 0L) + increments[i]);
        }
        stats.putLong("best", Math.max(stats.getLongOr("best", 0L), round.multiplierHundredths()));
        stats.putLong("largest", Math.max(stats.getLongOr("largest", 0L), round.payout));
        player.put(STATS, stats);
    }

    static CompoundTag snapshot(CompoundTag player) {
        var state = player.getCompoundOrEmpty(STATE).copy();
        state.put("statistics", player.getCompoundOrEmpty(STATS).copy());
        state.put(SlotsRankings.KEY, player.getCompoundOrEmpty(SlotsRankings.KEY).copy());
        return state;
    }

    private SlotsState() {}
}

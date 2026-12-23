package com.sss.gambling;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

final class SlotsRankings {
    static final String KEY = "bestWins";
    static final int LIMIT = 20;
    private static final Comparator<Win> PAYOUT = Comparator.comparingLong(Win::payout).reversed();
    private static final Comparator<Win> MULTIPLIER = (a, b) ->
            BigInteger.valueOf(b.payout()).multiply(BigInteger.valueOf(a.wager()))
                    .compareTo(BigInteger.valueOf(a.payout()).multiply(BigInteger.valueOf(b.wager())));
    private static final Comparator<Win> TIE = Comparator.comparingLong(Win::completedAt).thenComparing(Win::id);

    record Win(UUID id, long wager, long spent, long payout, long completedAt,
               int buy, boolean bonus, boolean superBonus, boolean secondChance, boolean maxWin) {
        long net() { return payout - spent; }

        private CompoundTag save() {
            var tag = new CompoundTag();
            tag.putUUID("id", id);
            tag.putLong("wager", wager);
            tag.putLong("spent", spent);
            tag.putLong("payout", payout);
            tag.putLong("completedAt", completedAt);
            tag.putInt("buy", buy);
            tag.putBoolean("bonus", bonus);
            tag.putBoolean("super", superBonus);
            tag.putBoolean("second", secondChance);
            tag.putBoolean("maxWin", maxWin);
            return tag;
        }
    }

    private SlotsRankings() {}

    static void record(CompoundTag player, UUID id, SlotsRules.Round round, long completedAt, boolean secondPlayed) {
        if (round.active() || round.payout <= round.spent) return;
        var win = new Win(id, round.wager, round.spent, round.payout, completedAt, round.buy,
                round.bonuses > 0, round.supers > 0, secondPlayed, round.maxWin());
        var rankings = player.getCompound(KEY);
        List<Win> multiplier = read(rankings, false);
        List<Win> payout = read(rankings, true);
        if (multiplier.stream().anyMatch(w -> w.id().equals(id)) || payout.stream().anyMatch(w -> w.id().equals(id))) return;
        rankings.put("multiplier", insert(multiplier, win, MULTIPLIER.thenComparing(PAYOUT).thenComparing(TIE)));
        rankings.put("payout", insert(payout, win, PAYOUT.thenComparing(MULTIPLIER).thenComparing(TIE)));
        player.put(KEY, rankings);
    }

    private static ListTag insert(List<Win> old, Win win, Comparator<Win> order) {
        old.add(win);
        old.sort(order);
        var next = new ListTag();
        for (int i = 0; i < Math.min(LIMIT, old.size()); i++) next.add(old.get(i).save());
        return next;
    }

    static List<Win> read(CompoundTag rankings, boolean byPayout) {
        var entries = rankings.getList(byPayout ? "payout" : "multiplier", Tag.TAG_COMPOUND);
        var wins = new ArrayList<Win>();
        for (int i = 0; i < Math.min(LIMIT, entries.size()); i++) {
            var tag = entries.getCompound(i);
            long wager = tag.getLong("wager"), spent = tag.getLong("spent"), payout = tag.getLong("payout");
            if (!tag.hasUUID("id") || wager <= 0 || spent < wager || payout <= spent) continue;
            wins.add(new Win(tag.getUUID("id"), wager, spent, payout, tag.getLong("completedAt"),
                    tag.getInt("buy"), tag.getBoolean("bonus"), tag.getBoolean("super"), tag.getBoolean("second"), tag.getBoolean("maxWin")));
        }
        return wins;
    }
}

package com.sss.gambling;

import com.sss.cryptoeconomy.PortNbt;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

import static com.sss.gambling.SlotsRules.*;

/** Presentation-only response to consumed scatter symbols in a confirmed spin checkpoint. */
final class SlotsBonusFlight {
    private static final int RECENT_ROUNDS = 64;
    private static final int MAX_FLIGHTS = 6;
    private static final long GLOW_MS = 1650;
    private final LinkedHashMap<UUID, Integer> seen = new LinkedHashMap<>();
    private final ArrayList<Activation> active = new ArrayList<>(MAX_FLIGHTS);

    record Symbol(int cell, int code) {}
    record Activation(UUID round, int spin, int mode, List<Symbol> symbols, long start, boolean reduced, boolean entering) {
        int travelMs() { return reduced ? 320 : 485; }
        int staggerMs() { return entering ? reduced ? 48 : 68 : 0; }
        long starts(int i) { return start + i * (long) staggerMs(); }
        long arrival() { return starts(symbols.size() - 1) + travelMs(); }
        boolean expired(long now) { return now >= arrival() + GLOW_MS; }
        float travel(int i, long now) { return smooth((now - starts(i)) / (float) travelMs()); }
        float glow(long now) {
            long age = now - arrival();
            if (age <= 0 || age >= GLOW_MS) return 0;
            return smooth(age / 140f) * smooth((GLOW_MS - age) / 1260f);
        }
        int hiddenMask(long now) {
            if (now < start) return 0;
            int bits = 0;
            for (int i = 0; i < symbols.size(); i++)
                if (now >= starts(i)) bits |= 1 << symbols.get(i).cell();
            return bits;
        }
    }

    /** Motion timing is independent of the reel's lock/end and packet dispatch. */
    void accept(CompoundTag previous, CompoundTag snapshot, List<CompoundTag> frames,
                boolean animate, long start, boolean reduced) {
        if (!PortNbt.hasUuid(snapshot, "id")) return;
        UUID round = PortNbt.uuid(snapshot, "id");
        int spin = snapshot.getIntOr("spins", 0);
        Integer already = seen.get(round);
        if (already != null && spin <= already) return;
        seen.put(round, spin);
        if (seen.size() > RECENT_ROUNDS) {
            var entries = seen.entrySet().iterator();
            entries.next();
            entries.remove();
        }
        if (!animate || spin <= 0 || frames.isEmpty() || !snapshot.getBooleanOr("active", false)
                || snapshot.getBooleanOr("maxWin", false)) return;
        boolean same = PortNbt.hasUuid(previous, "id") && round.equals(PortNbt.uuid(previous, "id"));
        if (same ? spin != previous.getIntOr("spins", 0) + 1 : spin != 1 || snapshot.getIntOr("buy", 0) != 0) return;
        int granted = snapshot.getIntOr("granted", 0);
        int oldGranted = same ? previous.getIntOr("granted", 0) : 0;
        if (granted <= oldGranted) return; // A capped/rejected retrigger grants no real award.
        int mode = snapshot.getIntOr("mode", 0), played = snapshot.getIntOr("previousMode", 0);
        if (mode < BONUS || mode > SUPER || played > mode) return;
        int[] last = SlotsState.board(frames.get(frames.size() - 1)), terminal = SlotsState.board(snapshot);
        var symbols = new ArrayList<Symbol>(6);
        if (mode == SUPER && played < SUPER) {
            // The server prioritizes Super when both triples are present. No second normal award.
            appendConsumed(symbols, last, terminal, SUPER_SCATTER);
        } else {
            // Same-mode extensions consume real triples even inside a paid 25-spin Bonus.
            appendConsumed(symbols, last, terminal, SCATTER);
            if (mode == SUPER) appendConsumed(symbols, last, terminal, SUPER_SCATTER);
        }
        if (symbols.isEmpty()) return;
        if (active.size() == MAX_FLIGHTS) active.remove(0);
        active.add(new Activation(round, spin, mode, List.copyOf(symbols), start, reduced, mode > played));
    }

    private static void appendConsumed(ArrayList<Symbol> out, int[] before, int[] after, int code) {
        if (count(before, code) != 3 || count(after, code) != 0) return;
        for (int cell = 0; cell < CELLS; cell++)
            if (before[cell] == code) out.add(new Symbol(cell, code));
    }

    List<Activation> active(long now) {
        active.removeIf(e -> e.expired(now));
        return active;
    }

    int hiddenMask(UUID round, int spin, long now) {
        for (var event : active)
            if (event.round().equals(round) && event.spin() == spin) return event.hiddenMask(now);
        return 0;
    }

    void leave() { active.clear(); }

    static float smooth(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }
}

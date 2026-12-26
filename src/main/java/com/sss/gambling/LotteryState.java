package com.sss.gambling;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.UUID;
import java.util.random.RandomGenerator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

final class LotteryState {
    static final String KEY = "lottery";

    interface Account {
        BigInteger balance();
        void setBalance(BigInteger balance);
        void record(CompoundTag ticket);
    }

    private LotteryState() {}

    static CompoundTag data(CompoundTag player) {
        if (!player.contains(KEY, Tag.TAG_COMPOUND)) player.put(KEY, new CompoundTag());
        return player.getCompound(KEY);
    }

    static CompoundTag active(CompoundTag data) {
        return data.getCompound("active");
    }

    static LotteryRules.Type type(CompoundTag ticket) {
        return LotteryRules.Type.fromId(ticket.getInt("type"));
    }

    static boolean belongs(CompoundTag ticket, UUID player, UUID id) {
        return ticket.hasUUID("id") && ticket.hasUUID("owner")
            && ticket.getUUID("id").equals(id) && ticket.getUUID("owner").equals(player);
    }

    static CompoundTag repeatSource(CompoundTag data, UUID owner, UUID id) {
        var history = data.getList("history", Tag.TAG_COMPOUND);
        CompoundTag last = history.getCompound(0);
        return last.getBoolean("complete") && belongs(last, owner, id) ? last : null;
    }

    static CompoundTag newTicket(UUID player, UUID id, LotteryRules.Type type, long price, RandomGenerator rng) {
        int[] cells = new int[type.cells];
        int bonus = LotteryRules.generate(type, rng, cells);
        CompoundTag ticket = new CompoundTag();
        ticket.putUUID("id", id);
        ticket.putUUID("owner", player);
        ticket.putInt("type", type.ordinal());
        ticket.putInt("revision", LotteryRules.REVISION);
        ticket.putLong("price", price);
        ticket.putIntArray("cells", cells);
        ticket.putInt("bonus", bonus);
        ticket.putLongArray("scratch64", new long[type.cells * LotteryScratch.SIZE]);
        ticket.putIntArray("order", new int[0]);
        return ticket;
    }

    static LotteryScratch mask(CompoundTag ticket, int cell) {
        return LotteryScratch.read(ticket.getLongArray("scratch64"), ticket.getLongArray("masks"), cell);
    }

    static boolean scratch(CompoundTag ticket, int cell, LotteryScratch mask) {
        LotteryRules.Type type = type(ticket);
        if (type == null || ticket.getBoolean("complete") || cell < 0 || cell >= type.cells) return false;
        int choice = 1 << cell;
        int revealed = ticket.getInt("revealed"), selected = ticket.getInt("selected");
        if ((revealed & choice) != 0 || type == LotteryRules.Type.LUCKY && cell == 5 && (revealed & 31) != 31) return false;
        if (mask == null) return false;
        boolean round = type == LotteryRules.Type.LUCKY;
        LotteryScratch previous = mask(ticket, cell);
        LotteryScratch merged = new LotteryScratch(previous.copyRows());
        merged.merge(mask);
        merged.limit(round);
        if (merged.empty() || merged.equals(previous)) return false;
        if ((selected & choice) == 0) {
            if (Integer.bitCount(selected) >= type.picks) return false;
            ticket.putInt("selected", selected | choice);
            int[] order = ticket.getIntArray("order");
            order = Arrays.copyOf(order, order.length + 1);
            order[order.length - 1] = cell;
            ticket.putIntArray("order", order);
        }
        long[] stored = ticket.getLongArray("scratch64");
        if (stored.length != type.cells * LotteryScratch.SIZE) {
            stored = new long[type.cells * LotteryScratch.SIZE];
            for (int i = 0; i < type.cells; i++) mask(ticket, i).write(stored, i);
        }
        if (merged.revealed(round)) ticket.putInt("revealed", revealed | choice);
        merged.write(stored, cell);
        ticket.putLongArray("scratch64", stored);
        // Keep legacy progress readable until the new format is first written.
        ticket.remove("masks");
        return true;
    }

    static int autoCell(CompoundTag ticket, RandomGenerator rng) {
        LotteryRules.Type type = type(ticket);
        if (type == null || ticket.getBoolean("complete")) return -1;
        int revealed = ticket.getInt("revealed"), selected = ticket.getInt("selected");
        for (int i : ticket.getIntArray("order")) {
            if ((revealed & (1 << i)) == 0) return i;
        }
        int available = ((1 << type.cells) - 1) & ~selected;
        int count = Integer.bitCount(available);
        if (count == 0 || Integer.bitCount(selected) >= type.picks) return -1;
        int index = type == LotteryRules.Type.TREASURE ? rng.nextInt(count) : 0;
        while (index-- > 0) available &= available - 1;
        return Integer.numberOfTrailingZeros(available);
    }

    static boolean finish(CompoundTag ticket, long timestamp) {
        LotteryRules.Type type = type(ticket);
        if (type == null || ticket.getBoolean("complete") || Integer.bitCount(ticket.getInt("revealed")) != type.picks) return false;
        var outcome = LotteryRules.evaluate(type, ticket.getIntArray("cells"), ticket.getInt("revealed"), ticket.getInt("bonus"), ticket.getInt("revision"));
        ticket.putInt("units", outcome.units());
        ticket.putInt("base", outcome.baseHundredths());
        ticket.putInt("factor", outcome.bonusHundredths());
        ticket.putInt("tnt", outcome.tnt());
        ticket.putInt("match", outcome.match());
        ticket.putInt("symbol", outcome.symbol());
        ticket.putBoolean("big", outcome.big());
        ticket.putBoolean("max", outcome.max(type));
        ticket.putLong("payout", outcome.payout(ticket.getLong("price")));
        ticket.putLong("completedAt", timestamp);
        ticket.putBoolean("complete", true);
        return true;
    }

    static void prepare(CompoundTag data, CompoundTag ticket, BigInteger before, boolean settle) {
        if (data.contains("operation")) throw new IllegalStateException("Lottery operation already in progress");
        CompoundTag current = active(data);
        UUID id = ticket.getUUID("id");
        if (settle) {
            if (!current.hasUUID("id") || !id.equals(current.getUUID("id")) || !ticket.getBoolean("complete")) {
                throw new IllegalStateException("Only a completed active ticket can settle");
            }
        } else if (current.hasUUID("id") || ticket.getBoolean("complete") || before.compareTo(BigInteger.valueOf(ticket.getLong("price"))) < 0) {
            throw new IllegalStateException("Only a new, funded ticket can be purchased");
        }
        CompoundTag operation = new CompoundTag();
        operation.put("ticket", ticket.copy());
        operation.putBoolean("settle", settle);
        operation.putString("before", before.toString());
        long delta = settle ? ticket.getLong("payout") : -ticket.getLong("price");
        operation.putString("after", before.add(BigInteger.valueOf(delta)).toString());
        data.put("operation", operation);
    }

    // Legacy ticket records can remain after an interrupted wallet operation.
    // If a recovery cannot identify either recorded balance, preserve the journal for diagnosis.
    static boolean recover(CompoundTag data, UUID player, Account account) {
        if (!data.contains("operation")) return true;
        CompoundTag operation = data.getCompound("operation"), ticket = operation.getCompound("ticket");
        if (!ticket.hasUUID("id") || !belongs(ticket, player, ticket.getUUID("id"))) return false;
        BigInteger before, after;
        try {
            before = new BigInteger(operation.getString("before"));
            after = new BigInteger(operation.getString("after"));
        } catch (NumberFormatException invalid) {
            return false;
        }
        if (before.signum() < 0 || after.signum() < 0) return false;
        BigInteger actual = account.balance();
        if (actual.equals(before)) account.setBalance(after);
        else if (!actual.equals(after)) return false;
        UUID id = ticket.getUUID("id");
        if (operation.getBoolean("settle")) {
            ListTag history = data.getList("history", Tag.TAG_COMPOUND);
            if (!history.stream().map(CompoundTag.class::cast).anyMatch(t -> t.hasUUID("id") && id.equals(t.getUUID("id")))) {
                account.record(ticket);
                addStatistics(data, ticket, true);
                ticket.remove("scratch64");
                ticket.remove("masks");
                history.add(0, ticket);
                if (history.size() > GamblingNetwork.HISTORY_PER_GAME) history.remove(history.size() - 1);
                data.put("history", history);
            }
            data.remove("active");
        } else if (!active(data).hasUUID("id")) {
            addStatistics(data, ticket, false);
            data.put("active", ticket);
        }
        data.remove("operation");
        return true;
    }

    static CompoundTag publicTicket(CompoundTag ticket) {
        if (!ticket.hasUUID("id")) return new CompoundTag();
        CompoundTag view = ticket.copy();
        view.remove("owner");
        if (view.getBoolean("complete")) {
            view.remove("scratch64");
            view.remove("masks");
        } else {
            int selected = view.getInt("selected"), revealed = view.getInt("revealed");
            int[] cells = view.getIntArray("cells");
            for (int i = 0; i < cells.length; ++i) {
                if ((selected & 1 << i) == 0) cells[i] = -1;
            }
            boolean known = type(ticket) == LotteryRules.Type.LUCKY ? (selected & 1 << 5) != 0 : false;
            if (type(ticket) == LotteryRules.Type.TREASURE) {
                for (int i = 0; i < cells.length; ++i) {
                    if ((revealed & 1 << i) != 0 && cells[i] == LotteryRules.Symbol.HEART.ordinal()) known = true;
                }
            }
            if (!known) view.remove("bonus");
        }
        return view;
    }

    static CompoundTag snapshot(CompoundTag data) {
        CompoundTag view = new CompoundTag();
        view.put("active", publicTicket(active(data)));
        ListTag history = new ListTag();
        for (Tag item : data.getList("history", Tag.TAG_COMPOUND)) history.add(publicTicket((CompoundTag) item));
        view.put("history", history);
        var publicStats = data.getCompound("stats").copy();
        for (var type : LotteryRules.Type.values()) publicStats.getCompound(Integer.toString(type.ordinal())).remove(GamblingStatCounters.INVALID);
        view.put("stats", publicStats);
        return view;
    }

    private static void addStatistics(CompoundTag data, CompoundTag ticket, boolean complete) {
        CompoundTag byType = data.getCompound("stats");
        String key = Integer.toString(ticket.getInt("type"));
        CompoundTag stats = byType.getCompound(key);
        long price = ticket.getLong("price"), payout = ticket.getLong("payout");
        if (!complete) {
            increment(stats, "bought", 1);
            increment(stats, "turnover", price);
        } else {
            increment(stats, "complete", 1);
            increment(stats, payout > price ? "profit" : payout == price ? "refund" : "loss", 1);
            increment(stats, "spent", price);
            increment(stats, "paid", payout);
            if (ticket.getBoolean("big")) increment(stats, "big", 1);
            if (ticket.getBoolean("max")) increment(stats, "max", 1);
            stats.putLong("bestPayout", Math.max(stats.getLong("bestPayout"), payout));
            stats.putInt("bestUnits", Math.max(stats.getInt("bestUnits"), ticket.getInt("units")));
            if (type(ticket) == LotteryRules.Type.LUCKY) {
                int count = ticket.getInt("match");
                if (count >= 3) {
                    increment(stats, "match_" + count, 1);
                    increment(stats, "symbol_" + ticket.getInt("symbol"), 1);
                }
                increment(stats, "bonus_" + ticket.getInt("bonus"), 1);
            } else {
                int[] cells = ticket.getIntArray("cells");
                int selected = ticket.getInt("selected");
                for (int i = 0; i < cells.length; ++i) {
                    if ((selected & 1 << i) != 0) increment(stats, "symbol_" + cells[i], 1);
                }
                increment(stats, "treasures", LotteryRules.Type.TREASURE.picks);
                increment(stats, "tnt", ticket.getInt("tnt"));
                if (ticket.getInt("factor") > 0) {
                    increment(stats, "hearts", 1);
                    increment(stats, "bonus_" + ticket.getInt("factor"), 1);
                }
            }
        }
        byType.put(key, stats);
        data.put("stats", byType);
    }

    static BigInteger amount(CompoundTag tag, String key) {
        return GamblingStatCounters.read(tag, key);
    }

    private static void increment(CompoundTag stats, String key, long delta) {
        stats.putString(key, amount(stats, key).add(BigInteger.valueOf(delta)).toString());
    }
}

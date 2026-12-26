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
        if (!com.sss.cryptoeconomy.PortNbt.contains(player,KEY, Tag.TAG_COMPOUND)) player.put(KEY, new CompoundTag());
        return player.getCompoundOrEmpty(KEY);
    }

    static CompoundTag active(CompoundTag data) {
        return data.getCompoundOrEmpty("active");
    }

    static LotteryRules.Type type(CompoundTag ticket) {
        return LotteryRules.Type.fromId(ticket.getIntOr("type", 0));
    }

    static boolean belongs(CompoundTag ticket, UUID player, UUID id) {
        return com.sss.cryptoeconomy.PortNbt.hasUuid(ticket,"id") && com.sss.cryptoeconomy.PortNbt.hasUuid(ticket,"owner")
            && com.sss.cryptoeconomy.PortNbt.uuid(ticket,"id").equals(id) && com.sss.cryptoeconomy.PortNbt.uuid(ticket,"owner").equals(player);
    }

    static CompoundTag repeatSource(CompoundTag data, UUID owner, UUID id) {
        var history = com.sss.cryptoeconomy.PortNbt.list(data,"history", Tag.TAG_COMPOUND);
        CompoundTag last = history.getCompoundOrEmpty(0);
        return last.getBooleanOr("complete", false) && belongs(last, owner, id) ? last : null;
    }

    static CompoundTag newTicket(UUID player, UUID id, LotteryRules.Type type, long price, RandomGenerator rng) {
        int[] cells = new int[type.cells];
        int bonus = LotteryRules.generate(type, rng, cells);
        CompoundTag ticket = new CompoundTag();
        com.sss.cryptoeconomy.PortNbt.putUuid(ticket,"id", id);
        com.sss.cryptoeconomy.PortNbt.putUuid(ticket,"owner", player);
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
        return LotteryScratch.read(com.sss.cryptoeconomy.PortNbt.longArray(ticket,"scratch64"), com.sss.cryptoeconomy.PortNbt.longArray(ticket,"masks"), cell);
    }

    static boolean scratch(CompoundTag ticket, int cell, LotteryScratch mask) {
        LotteryRules.Type type = type(ticket);
        if (type == null || ticket.getBooleanOr("complete", false) || cell < 0 || cell >= type.cells) return false;
        int choice = 1 << cell;
        int revealed = ticket.getIntOr("revealed", 0), selected = ticket.getIntOr("selected", 0);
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
            int[] order = com.sss.cryptoeconomy.PortNbt.intArray(ticket,"order");
            order = Arrays.copyOf(order, order.length + 1);
            order[order.length - 1] = cell;
            ticket.putIntArray("order", order);
        }
        long[] stored = com.sss.cryptoeconomy.PortNbt.longArray(ticket,"scratch64");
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
        if (type == null || ticket.getBooleanOr("complete", false)) return -1;
        int revealed = ticket.getIntOr("revealed", 0), selected = ticket.getIntOr("selected", 0);
        for (int i : com.sss.cryptoeconomy.PortNbt.intArray(ticket,"order")) {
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
        if (type == null || ticket.getBooleanOr("complete", false) || Integer.bitCount(ticket.getIntOr("revealed", 0)) != type.picks) return false;
        var outcome = LotteryRules.evaluate(type, com.sss.cryptoeconomy.PortNbt.intArray(ticket,"cells"), ticket.getIntOr("revealed", 0), ticket.getIntOr("bonus", 0), ticket.getIntOr("revision", 0));
        ticket.putInt("units", outcome.units());
        ticket.putInt("base", outcome.baseHundredths());
        ticket.putInt("factor", outcome.bonusHundredths());
        ticket.putInt("tnt", outcome.tnt());
        ticket.putInt("match", outcome.match());
        ticket.putInt("symbol", outcome.symbol());
        ticket.putBoolean("big", outcome.big());
        ticket.putBoolean("max", outcome.max(type));
        ticket.putLong("payout", outcome.payout(ticket.getLongOr("price", 0L)));
        ticket.putLong("completedAt", timestamp);
        ticket.putBoolean("complete", true);
        return true;
    }

    static void prepare(CompoundTag data, CompoundTag ticket, BigInteger before, boolean settle) {
        if (data.contains("operation")) throw new IllegalStateException("Lottery operation already in progress");
        CompoundTag current = active(data);
        UUID id = com.sss.cryptoeconomy.PortNbt.uuid(ticket,"id");
        if (settle) {
            if (!com.sss.cryptoeconomy.PortNbt.hasUuid(current,"id") || !id.equals(com.sss.cryptoeconomy.PortNbt.uuid(current,"id")) || !ticket.getBooleanOr("complete", false)) {
                throw new IllegalStateException("Only a completed active ticket can settle");
            }
        } else if (com.sss.cryptoeconomy.PortNbt.hasUuid(current,"id") || ticket.getBooleanOr("complete", false) || before.compareTo(BigInteger.valueOf(ticket.getLongOr("price", 0L))) < 0) {
            throw new IllegalStateException("Only a new, funded ticket can be purchased");
        }
        CompoundTag operation = new CompoundTag();
        operation.put("ticket", ticket.copy());
        operation.putBoolean("settle", settle);
        operation.putString("before", before.toString());
        long delta = settle ? ticket.getLongOr("payout", 0L) : -ticket.getLongOr("price", 0L);
        operation.putString("after", before.add(BigInteger.valueOf(delta)).toString());
        data.put("operation", operation);
    }

    // Legacy ticket records can remain after an interrupted wallet operation.
    // If a recovery cannot identify either recorded balance, preserve the journal for diagnosis.
    static boolean recover(CompoundTag data, UUID player, Account account) {
        if (!data.contains("operation")) return true;
        CompoundTag operation = data.getCompoundOrEmpty("operation"), ticket = operation.getCompoundOrEmpty("ticket");
        if (!com.sss.cryptoeconomy.PortNbt.hasUuid(ticket,"id") || !belongs(ticket, player, com.sss.cryptoeconomy.PortNbt.uuid(ticket,"id"))) return false;
        BigInteger before, after;
        try {
            before = new BigInteger(operation.getStringOr("before", ""));
            after = new BigInteger(operation.getStringOr("after", ""));
        } catch (NumberFormatException invalid) {
            return false;
        }
        if (before.signum() < 0 || after.signum() < 0) return false;
        BigInteger actual = account.balance();
        if (actual.equals(before)) account.setBalance(after);
        else if (!actual.equals(after)) return false;
        UUID id = com.sss.cryptoeconomy.PortNbt.uuid(ticket,"id");
        if (operation.getBooleanOr("settle", false)) {
            ListTag history = com.sss.cryptoeconomy.PortNbt.list(data,"history", Tag.TAG_COMPOUND);
            if (!history.stream().map(CompoundTag.class::cast).anyMatch(t -> com.sss.cryptoeconomy.PortNbt.hasUuid(t,"id") && id.equals(com.sss.cryptoeconomy.PortNbt.uuid(t,"id")))) {
                account.record(ticket);
                addStatistics(data, ticket, true);
                ticket.remove("scratch64");
                ticket.remove("masks");
                history.add(0, ticket);
                if (history.size() > GamblingNetwork.HISTORY_PER_GAME) history.remove(history.size() - 1);
                data.put("history", history);
            }
            data.remove("active");
        } else if (!com.sss.cryptoeconomy.PortNbt.hasUuid(active(data),"id")) {
            addStatistics(data, ticket, false);
            data.put("active", ticket);
        }
        data.remove("operation");
        return true;
    }

    static CompoundTag publicTicket(CompoundTag ticket) {
        if (!com.sss.cryptoeconomy.PortNbt.hasUuid(ticket,"id")) return new CompoundTag();
        CompoundTag view = ticket.copy();
        view.remove("owner");
        if (view.getBooleanOr("complete", false)) {
            view.remove("scratch64");
            view.remove("masks");
        } else {
            int selected = view.getIntOr("selected", 0), revealed = view.getIntOr("revealed", 0);
            int[] cells = com.sss.cryptoeconomy.PortNbt.intArray(view,"cells");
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
        for (Tag item : com.sss.cryptoeconomy.PortNbt.list(data,"history", Tag.TAG_COMPOUND)) history.add(publicTicket((CompoundTag) item));
        view.put("history", history);
        var publicStats = data.getCompoundOrEmpty("stats").copy();
        for (var type : LotteryRules.Type.values()) publicStats.getCompoundOrEmpty(Integer.toString(type.ordinal())).remove(GamblingStatCounters.INVALID);
        view.put("stats", publicStats);
        return view;
    }

    private static void addStatistics(CompoundTag data, CompoundTag ticket, boolean complete) {
        CompoundTag byType = data.getCompoundOrEmpty("stats");
        String key = Integer.toString(ticket.getIntOr("type", 0));
        CompoundTag stats = byType.getCompoundOrEmpty(key);
        long price = ticket.getLongOr("price", 0L), payout = ticket.getLongOr("payout", 0L);
        if (!complete) {
            increment(stats, "bought", 1);
            increment(stats, "turnover", price);
        } else {
            increment(stats, "complete", 1);
            increment(stats, payout > price ? "profit" : payout == price ? "refund" : "loss", 1);
            increment(stats, "spent", price);
            increment(stats, "paid", payout);
            if (ticket.getBooleanOr("big", false)) increment(stats, "big", 1);
            if (ticket.getBooleanOr("max", false)) increment(stats, "max", 1);
            stats.putLong("bestPayout", Math.max(stats.getLongOr("bestPayout", 0L), payout));
            stats.putInt("bestUnits", Math.max(stats.getIntOr("bestUnits", 0), ticket.getIntOr("units", 0)));
            if (type(ticket) == LotteryRules.Type.LUCKY) {
                int count = ticket.getIntOr("match", 0);
                if (count >= 3) {
                    increment(stats, "match_" + count, 1);
                    increment(stats, "symbol_" + ticket.getIntOr("symbol", 0), 1);
                }
                increment(stats, "bonus_" + ticket.getIntOr("bonus", 0), 1);
            } else {
                int[] cells = com.sss.cryptoeconomy.PortNbt.intArray(ticket,"cells");
                int selected = ticket.getIntOr("selected", 0);
                for (int i = 0; i < cells.length; ++i) {
                    if ((selected & 1 << i) != 0) increment(stats, "symbol_" + cells[i], 1);
                }
                increment(stats, "treasures", LotteryRules.Type.TREASURE.picks);
                increment(stats, "tnt", ticket.getIntOr("tnt", 0));
                if (ticket.getIntOr("factor", 0) > 0) {
                    increment(stats, "hearts", 1);
                    increment(stats, "bonus_" + ticket.getIntOr("factor", 0), 1);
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

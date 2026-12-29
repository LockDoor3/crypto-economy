package com.sss.cryptoexchange.economy;

import com.sss.cryptoexchange.economy.UsdtLedger.HistoryRow;
import com.sss.cryptoexchange.economy.UsdtLedger.Operation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Bounded, per-player projection for the wallet screen. Not the source of truth for receipts
 * or balances. Its owning ledger serializes access and checks readability before queries.
 */
final class LedgerDisplayHistory {
    // EnumMap iteration order also determines the stable order of ties in ALL_UI.
    private enum Category { TRN, SPT, FUT, MIN, SHOP, REALTY, OTHER }

    private static final Comparator<HistoryRow> NEWEST_FIRST =
            Comparator.comparing((HistoryRow row) -> row.entry().time()).reversed();
    private final Map<UUID, EnumMap<Category, ArrayDeque<HistoryRow>>> byPlayer = new HashMap<>();

    private static Category categoryOf(Operation operation) {
        return switch (operation) {
            case TRANSFER, SPOT_TRANSFER -> Category.TRN;
            case MINING_CREDIT -> Category.MIN;
            case SHOP_PURCHASE, SHOP_SALE -> Category.SHOP;
            case REALTY_PURCHASE, REALTY_REFUND -> Category.REALTY;
            default -> operation.name().startsWith("SPOT_") ? Category.SPT
                    : operation.name().startsWith("FUT_") ? Category.FUT : Category.OTHER;
        };
    }

    void add(UUID player, HistoryRow row, boolean recovered) {
        Category category = categoryOf(row.entry().operation());
        var categories = byPlayer.computeIfAbsent(player, key -> new EnumMap<>(Category.class));
        var entries = categories.computeIfAbsent(category, key -> new ArrayDeque<>());
        entries.addFirst(row);
        if (recovered) {
            var ordered = new ArrayList<>(entries);
            ordered.sort(NEWEST_FIRST);
            entries.clear();
            entries.addAll(ordered);
        }
        while (entries.size() > UsdtLedger.DISPLAY_CATEGORY_LIMIT) entries.removeLast();
    }

    List<HistoryRow> page(UUID player, String category, int offset) {
        var categories = byPlayer.get(player);
        if (categories == null) return List.of();

        var rows = new ArrayList<HistoryRow>();
        boolean all = category.equals("ALL_UI");
        if (all) {
            categories.values().forEach(rows::addAll);
            rows.sort(NEWEST_FIRST);
        } else {
            var entries = categories.get(Category.valueOf(category));
            if (entries != null) rows.addAll(entries);
        }

        int limit = all ? UsdtLedger.HISTORY_LIMIT : UsdtLedger.DISPLAY_CATEGORY_LIMIT;
        var striped = new ArrayList<HistoryRow>();
        for (int i = offset; i < rows.size() && striped.size() < limit; i++)
            striped.add(rows.get(i).withStripe((striped.size() & 1) == 1));
        return List.copyOf(striped);
    }
}

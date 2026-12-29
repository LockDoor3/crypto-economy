package com.sss.cryptoexchange.economy;

import com.sss.cryptoexchange.economy.UsdtLedger.Entry;
import com.sss.cryptoexchange.economy.UsdtLedger.HistoryRow;
import com.sss.cryptoexchange.economy.UsdtLedger.Operation;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Characterization of the bounded UI projection, independent of wallet arithmetic and storage. */
public final class LedgerDisplayHistoryTest {
    private static final UUID OWNER = new UUID(0, 1000), OTHER = new UUID(0, 1001);

    private static HistoryRow row(Operation operation, long id, long time) {
        var entry = new Entry(new UUID(0, id), Instant.ofEpochMilli(time), operation, OWNER, null, BigDecimal.TEN);
        return new HistoryRow(entry, true, null, BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ZERO);
    }

    private static void check(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }

    public static void main(String[] args) {
        var index = new LedgerDisplayHistory();
        var operations = List.of(Operation.SPOT_TRANSFER, Operation.SPOT_ORDER, Operation.FUT_CANCEL_LIMIT,
                Operation.MINING_CREDIT, Operation.SHOP_SALE, Operation.REALTY_REFUND, Operation.GIVE);
        var categories = List.of("TRN", "SPT", "FUT", "MIN", "SHOP", "REALTY", "OTHER");
        for (int i = operations.size() - 1; i >= 0; i--)
            index.add(OWNER, row(operations.get(i), i, 100), false);
        var all = index.page(OWNER, "ALL_UI", 0);
        for (int i = 0; i < operations.size(); i++) {
            var expected = operations.get(i);
            check(index.page(OWNER, categories.get(i), 0).get(0).entry().operation() == expected, categories.get(i));
            check(all.get(i).entry().operation() == expected, "stable order across equal timestamps");
            check(all.get(i).alternate() == ((i & 1) == 1), "stripe alignment");
            check(all.get(i).turnover().equals(BigDecimal.ONE), "display snapshot metadata");
        }
        check(index.page(OTHER, "ALL_UI", 0).isEmpty(), "owner isolation");
        index.add(OWNER, row(Operation.TRANSFER, 8, 50), true);
        index.add(OWNER, row(Operation.TRANSFER, 9, 75), true);
        var page = index.page(OWNER, "TRN", 1);
        check(page.size() == 2 && page.get(0).entry().id().getLeastSignificantBits() == 9
                && page.get(1).entry().id().getLeastSignificantBits() == 8, "recovery sort and offset");
        check(!page.get(0).alternate() && page.get(1).alternate(), "offset restarts striping");
        try {
            page.clear();
            throw new AssertionError("pages must be immutable");
        } catch (UnsupportedOperationException expected) { }

        for (int i = 0; i < operations.size(); i++)
            for (int n = 0; n < UsdtLedger.DISPLAY_CATEGORY_LIMIT + 10; n++)
                index.add(OWNER, row(operations.get(i), 10000L * (i + 1) + n, 1000 + n), false);
        var capped = index.page(OWNER, "TRN", 0);
        check(capped.size() == UsdtLedger.DISPLAY_CATEGORY_LIMIT
                && capped.get(capped.size() - 1).entry().id().getLeastSignificantBits() == 10010,
                "evict oldest within each category");
        check(index.page(OWNER, "ALL_UI", 0).size() == UsdtLedger.HISTORY_LIMIT, "combined limit");
        check(index.page(OWNER, "ALL_UI", Integer.MAX_VALUE).isEmpty(), "offset beyond end");
        System.out.println("Ledger display history categories, recovery, limits and pagination passed.");
    }
}

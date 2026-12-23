package com.sss.cryptoexchange.client;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

final class WalletAssetOrder {
    private WalletAssetOrder() {}
    record Entry<A extends Enum<A>, Q>(A asset, BigDecimal quantity, BigDecimal value, Q data, boolean pinned) {}
    record Item<A extends Enum<A>, Q>(int start, int height, Entry<A,Q> entry, boolean pinnedHeader) {}
    record Layout<A extends Enum<A>, Q>(List<Item<A,Q>> items, int height) {}

    static <A extends Enum<A>,Q> Layout<A,Q> layout(List<Entry<A,Q>> input, int row, int line, int gap, boolean headers) {
        var sorted = new ArrayList<>(input);
        sorted.sort(Comparator.comparing((Entry<A,Q> e) -> !e.pinned())
                .thenComparingInt(WalletAssetOrder::tier)
                .thenComparing(Entry::value, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparingInt(e -> e.asset().ordinal()));
        var result = new ArrayList<Item<A,Q>>();
        int y = 0;
        Boolean lastPinned = null;
        for(var entry : sorted) {
            if(lastPinned == null || lastPinned != entry.pinned()){
                if(headers){
                    if(lastPinned != null)y+=gap;
                    result.add(new Item<>(y,line+4,null,entry.pinned()));
                    y+=line+4;
                }
                lastPinned = entry.pinned();
            }
            result.add(new Item<>(y,row,entry,false));
            y+=row;
        }
        return new Layout<>(List.copyOf(result),y);
    }

    static boolean selectable(boolean selling, BigDecimal free) {
        return !selling || (free != null && free.signum() > 0);
    }

    static boolean visible(boolean selling, boolean pinned, BigDecimal free) {
        return selectable(selling, free);
    }

    private static int tier(Entry<?,?> e){
        if(e.value()!=null&&e.value().signum()>0)return 0;
        if(e.quantity()!=null&&e.quantity().signum()>0)return 1;
        return e.quantity()!=null?2:3;
    }
}

package com.sss.cryptoeconomy.realty;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Placement-local Hide state. Bulk restore only owns changes it applied itself. */
final class RealtyMaterialHiding<K> {
    private final Set<K> hidden = new HashSet<>();
    private final Set<K> view = Collections.unmodifiableSet(hidden);
    private final Set<K> addedByBulk = new HashSet<>();
    private boolean bulk;

    Set<K> hidden() { return view; }
    boolean bulk() { return bulk; }

    boolean toggle(K id, int limit) {
        if (!hidden.remove(id)) {
            if (hidden.size() >= limit) return false;
            hidden.add(id);
        }
        addedByBulk.remove(id); // From this click on, the user's explicit choice wins.
        return true;
    }

    boolean toggleBulk(Collection<K> ids, int limit) {
        if (bulk) {
            hidden.removeAll(addedByBulk);
            addedByBulk.clear();
            bulk = false;
        } else {
            var changes = new HashSet<>(ids);
            changes.removeAll(hidden);
            if (changes.size() > limit - hidden.size()) return false;
            addedByBulk.addAll(changes);
            hidden.addAll(changes);
            bulk = true;
        }
        return true;
    }

    static boolean unavailable(Long price, boolean pendingStudy) {
        return price == null || pendingStudy; // A zero price (e.g. water) is a real quote.
    }

    static boolean bulkEligible(Long price, boolean pendingStudy, boolean selectable, boolean hidden) {
        return !hidden && selectable && unavailable(price,pendingStudy);
    }

    static final int GRID = 4;
    record Footer(int backX,int backWidth,int bulkX,int bookmarkX,int actionWidth) {
        static Footer of(int panelX,int panelWidth) {
            int left = panelX+8, right = panelX+panelWidth-8;
            int usable = right-left-2*GRID;
            int back = Math.min(84, GRID*(usable/(3*GRID)));
            int action = Math.min(188, GRID*((usable-back)/(2*GRID)));
            return new Footer(left,back,right-2*action-GRID,right-action,action);
        }
    }
}

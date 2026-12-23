package com.sss.gambling;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.sss.gambling.GamblingNetwork.*;

final class RoundReveal {
    private final Set<UUID> seen = new LinkedHashSet<>();
    private Result pending;
    private long due;

    void sync(List<Result> history) {
        for (int i = history.size() - 1; i >= 0; i--) remember(history.get(i).id());
    }

    boolean stage(Result result, long deadline) {
        if (pending != null || seen.contains(result.id())) return false;
        remember(result.id());
        pending = result;
        due = deadline;
        return true;
    }

    Result pending() { return pending; }

    Result reveal(long now, boolean animated) {
        if (pending == null || animated && now < due) return null;
        Result result = pending;
        pending = null;
        return result;
    }

    private void remember(UUID id) {
        seen.add(id);
        if (seen.size() <= HISTORY_LIMIT) return;
        var ids = seen.iterator();
        ids.next();
        ids.remove();
    }
}


package com.sss.cryptoeconomy.realty;

import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class RealtyImportTasksTest {
    private static void must(boolean condition, String reason) {
        if (!condition) throw new AssertionError(reason);
    }
    public static void main(String[] args) {
        var calls = new AtomicInteger();
        var failure = new AtomicReference<Throwable>();
        var loaded = RealtyImportTasks.submit(() -> {
            calls.incrementAndGet();
            return "decoded";
        }, Runnable::run);
        must("decoded".equals(loaded.join()) && calls.get() == 1, "successful decode");
        var rejected = RealtyImportTasks.submit(() -> {
            calls.incrementAndGet();
            return "not admitted";
        }, r -> { throw new RejectedExecutionException("queue full"); });
        rejected.whenComplete((v,e) -> failure.set(e));
        must(rejected.isCompletedExceptionally() && failure.get() instanceof RejectedExecutionException
            && calls.get() == 1, "overloaded worker must deliver failure to session completion rather than throwing");
        var failed = RealtyImportTasks.submit(() -> { throw new IllegalStateException("decode"); }, Runnable::run);
        must(failed.isCompletedExceptionally(), "decode failure follows same future path");
        System.out.println("Realty import: accepted, saturated admission and decode failure completion passed.");
    }
}

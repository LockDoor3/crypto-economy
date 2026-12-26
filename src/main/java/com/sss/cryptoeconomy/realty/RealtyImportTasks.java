package com.sss.cryptoeconomy.realty;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Supplier;

/** Turn worker admission failures into the same completion path as decode failures. */
final class RealtyImportTasks {
    private RealtyImportTasks() {}
    static <T> CompletableFuture<T> submit(Supplier<T> decode, Executor worker) {
        try {
            return CompletableFuture.supplyAsync(decode, worker);
        } catch (RejectedExecutionException busy) {
            return CompletableFuture.failedFuture(busy);
        }
    }
}

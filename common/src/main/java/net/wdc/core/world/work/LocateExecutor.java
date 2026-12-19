package net.wdc.core.world.work;

import net.wdc.core.api.world.LocateResult;

import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;

public final class LocateExecutor {

    @FunctionalInterface
    public interface Job {
        LocateResult run(BooleanSupplier cancelled);
    }

    private static final Object LOCK = new Object();
    private static volatile ExecutorService executor;

    private LocateExecutor() {}

    private static ExecutorService executor() {
        ExecutorService local = executor;
        if (local != null) return local;
        synchronized (LOCK) {
            if (executor == null) executor = Executors.newFixedThreadPool(2, CoreThreads.workerFactory("WDC-Locate", Thread.NORM_PRIORITY - 1));
            return executor;
        }
    }

    public static CompletableFuture<LocateResult> submit(String targetId, Job job) {
        CompletableFuture<LocateResult> future = new CompletableFuture<>();
        executor().execute(() -> {
            if (future.isCancelled()) return;
            try {
                future.complete(job.run(future::isCancelled));
            } catch (CancellationException cancelled) {
                future.complete(LocateResult.without(LocateResult.Status.CANCELLED, targetId, 0, "cancelled"));
            } catch (RuntimeException | LinkageError failure) {
                future.complete(LocateResult.without(LocateResult.Status.FAILED, targetId, 0, failure.toString()));
            }
        });
        return future;
    }

    public static CompletableFuture<LocateResult> completed(LocateResult result) {
        return CompletableFuture.completedFuture(result);
    }

    public static void shutdown() {
        synchronized (LOCK) {
            ExecutorService local = executor;
            executor = null;
            if (local != null) local.shutdownNow();
        }
    }
}

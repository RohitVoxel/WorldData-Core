package net.wdc.core.api.snapshot;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.wdc.core.config.SnapshotLimits;
import net.wdc.core.config.WDCConfig;
import net.wdc.core.debug.WDCOps;
import net.wdc.core.world.live.LiveLevels;
import net.wdc.core.world.live.LiveSnapshots;
import net.wdc.core.world.live.RegionStitcher;
import net.wdc.core.world.live.SnapshotCache;
import net.wdc.core.world.live.WDCChunkAttachment;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;

public final class SnapshotApi {

    private static final String OPERATION = "snapshots (use snapshotAsync / regionSnapshotAsync from other threads; they run on the game thread)";

    public WDCChunkSnapshot snapshot(Level level, int chunkX, int chunkZ) {
        WDCOps.query();
        LiveLevels.requireOwningThread(level, OPERATION);
        return capture(LiveLevels.chunkNow(level, chunkX, chunkZ));
    }

    public WDCChunkSnapshot snapshot(String dimensionId, int chunkX, int chunkZ) {
        WDCOps.query();
        return capture(LiveLevels.loadedChunk(OPERATION, dimensionId, chunkX, chunkZ));
    }

    public CompletableFuture<WDCChunkSnapshot> snapshotAsync(Level level, int chunkX, int chunkZ) {
        return schedule(LiveLevels.executorOf(level), () -> snapshot(level, chunkX, chunkZ));
    }

    public CompletableFuture<WDCChunkSnapshot> snapshotAsync(String dimensionId, int chunkX, int chunkZ) {
        return schedule(LiveLevels.executorOf(dimensionId), () -> snapshot(dimensionId, chunkX, chunkZ));
    }

    public WDCRegionSnapshot regionSnapshot(Level level, int centerChunkX, int centerChunkZ, int radius) {
        WDCOps.query();
        int max = maxRadius();
        RegionStitcher.checkRadius(radius, max);
        LiveLevels.requireOwningThread(level, OPERATION);
        return RegionStitcher.stitch(centerChunkX, centerChunkZ, radius, max,
                (chunkX, chunkZ) -> capture(LiveLevels.chunkNow(level, chunkX, chunkZ)));
    }

    public WDCRegionSnapshot regionSnapshot(String dimensionId, int centerChunkX, int centerChunkZ, int radius) {
        WDCOps.query();
        int max = maxRadius();
        RegionStitcher.checkRadius(radius, max);
        LiveLevels.current(OPERATION);
        return RegionStitcher.stitch(centerChunkX, centerChunkZ, radius, max,
                (chunkX, chunkZ) -> capture(LiveLevels.loadedChunk(OPERATION, dimensionId, chunkX, chunkZ)));
    }

    public CompletableFuture<WDCRegionSnapshot> regionSnapshotAsync(Level level, int centerChunkX, int centerChunkZ, int radius) {
        return rejectedOrScheduled(radius, LiveLevels.executorOf(level), () -> regionSnapshot(level, centerChunkX, centerChunkZ, radius));
    }

    public CompletableFuture<WDCRegionSnapshot> regionSnapshotAsync(String dimensionId, int centerChunkX, int centerChunkZ, int radius) {
        return rejectedOrScheduled(radius, LiveLevels.executorOf(dimensionId), () -> regionSnapshot(dimensionId, centerChunkX, centerChunkZ, radius));
    }

    public int maxRegionRadius() {
        return maxRadius();
    }

    private static int maxRadius() {
        return SnapshotLimits.clamp(WDCConfig.get().maxRegionSnapshotRadius);
    }

    private static <T> CompletableFuture<T> rejectedOrScheduled(int radius, Executor executor, Supplier<T> task) {
        try {
            RegionStitcher.checkRadius(radius, maxRadius());
        } catch (IllegalArgumentException rejected) {
            CompletableFuture<T> failed = new CompletableFuture<>();
            failed.completeExceptionally(rejected);
            return failed;
        }
        return schedule(executor, task);
    }

    private static WDCChunkSnapshot capture(LevelChunk chunk) {
        if (chunk == null) return null;
        WDCChunkAttachment owner = LiveLevels.attachmentOf(chunk);
        if (owner == null || owner.unloaded) return null;
        return SnapshotCache.obtain(owner, () -> LiveSnapshots.capture(owner));
    }

    public static <T> CompletableFuture<T> schedule(Executor executor, Supplier<T> task) {
        CompletableFuture<T> future = new CompletableFuture<>();
        if (executor == null) {
            future.completeExceptionally(new IllegalStateException("WorldData Core has no running game thread for this level"));
            return future;
        }
        try {
            executor.execute(() -> {
                try {
                    future.complete(task.get());
                } catch (Throwable failure) {
                    future.completeExceptionally(failure);
                }
            });
        } catch (RuntimeException rejected) {
            future.completeExceptionally(rejected);
        }
        return future;
    }
}

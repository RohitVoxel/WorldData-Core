package net.wdc.core.world.live;

import net.wdc.core.api.snapshot.WDCChunkSnapshot;
import net.wdc.core.debug.WDCMetrics;

import java.lang.ref.SoftReference;
import java.util.function.Supplier;

public final class SnapshotCache {

    private SnapshotCache() {}

    public static WDCChunkSnapshot obtain(WDCChunkAttachment owner, Supplier<WDCChunkSnapshot> capture) {
        if (owner == null || owner.unloaded) return null;
        SoftReference<WDCChunkSnapshot> reference = owner.cachedSnapshot;
        if (reference != null && owner.cachedSnapshotVersion == owner.chunkVersion) {
            WDCChunkSnapshot cached = reference.get();
            if (cached != null) {
                WDCMetrics.increment(WDCMetrics.Counter.SNAPSHOT_CACHE_HIT);
                return cached;
            }
        }
        long started = WDCMetrics.startNanos();
        WDCChunkSnapshot fresh = capture.get();
        WDCMetrics.record(WDCMetrics.Timer.SNAPSHOT_CAPTURE, WDCMetrics.startNanos() - started);
        WDCMetrics.mark(WDCMetrics.Rate.SNAPSHOTS);
        WDCMetrics.increment(WDCMetrics.Counter.SNAPSHOT_REBUILD);
        if (fresh != null) {
            owner.cachedSnapshot = new SoftReference<>(fresh);
            owner.cachedSnapshotVersion = fresh.version();
        }
        return fresh;
    }
}

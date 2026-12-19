package net.wdc.core.api.spatial;

import net.minecraft.world.level.Level;
import net.wdc.core.api.request.BlockMatcher;
import net.wdc.core.api.snapshot.WDCRegionSnapshot;
import net.wdc.core.config.ScanLimits;
import net.wdc.core.config.WDCConfig;
import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.debug.WDCOps;
import net.wdc.core.debug.monitor.MonitorApi;
import net.wdc.core.debug.monitor.WDCApiMonitor;
import net.wdc.core.world.live.ScanSupport;
import net.wdc.core.world.voxel.RayMarcher;
import net.wdc.core.world.voxel.Raycasts;
import net.wdc.core.world.voxel.StateTest;
import net.wdc.core.world.voxel.VoxelSource;

public final class RaycastApi {

    private static final String OPERATION = "raycasts (pass a WDCRegionSnapshot to run them from other threads)";

    public boolean raycast(Level level, double ox, double oy, double oz, double dx, double dy, double dz, double maxDistance,
                           BlockMatcher stopOn, RaycastResult out) {
        return cast(ScanSupport.live(level, OPERATION), ox, oy, oz, dx, dy, dz, maxDistance, stopOn, out);
    }

    public boolean raycast(WDCRegionSnapshot region, double ox, double oy, double oz, double dx, double dy, double dz, double maxDistance,
                           BlockMatcher stopOn, RaycastResult out) {
        return cast(ScanSupport.snapshot(region), ox, oy, oz, dx, dy, dz, maxDistance, stopOn, out);
    }

    public int raycastPiercing(Level level, double ox, double oy, double oz, double dx, double dy, double dz, double maxDistance,
                               BlockMatcher stopOn, BlockMatcher recordHits, int maxHits, PiercingHitBuffer out) {
        return pierce(ScanSupport.live(level, OPERATION), ox, oy, oz, dx, dy, dz, maxDistance, stopOn, recordHits, maxHits, out);
    }

    public int raycastPiercing(WDCRegionSnapshot region, double ox, double oy, double oz, double dx, double dy, double dz, double maxDistance,
                               BlockMatcher stopOn, BlockMatcher recordHits, int maxHits, PiercingHitBuffer out) {
        return pierce(ScanSupport.snapshot(region), ox, oy, oz, dx, dy, dz, maxDistance, stopOn, recordHits, maxHits, out);
    }

    public int maxDistance() {
        return ScanLimits.rayDistance(WDCConfig.get().maxRaycastDistance);
    }

    public int maxPiercingHits() {
        return ScanLimits.piercingHits(WDCConfig.get().maxPiercingHits);
    }

    private boolean cast(VoxelSource source, double ox, double oy, double oz, double dx, double dy, double dz, double maxDistance,
                         BlockMatcher stopOn, RaycastResult out) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.RAYCAST_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(MonitorApi.RAYCAST, WDCApiMonitor.posKey((int) Math.floor(ox), (int) Math.floor(oy), (int) Math.floor(oz)));
        if (out == null) throw new IllegalArgumentException("out must not be null");
        StateTest stop = ScanSupport.test(stopOn);
        int cap = maxDistance();
        boolean capped = maxDistance > cap;
        double effective = capped ? cap : maxDistance;
        boolean hit = Raycasts.raycast(source, new RayMarcher(), ox, oy, oz, dx, dy, dz, effective, stop, out);
        out.capped = capped;
        if (capped) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
        if (hit) WDCMetrics.increment(WDCMetrics.Counter.RAYCAST_HITS);
        return hit;
    }

    private int pierce(VoxelSource source, double ox, double oy, double oz, double dx, double dy, double dz, double maxDistance,
                       BlockMatcher stopOn, BlockMatcher recordHits, int maxHits, PiercingHitBuffer out) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.RAYCAST_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(MonitorApi.RAYCAST_PIERCING, WDCApiMonitor.posKey((int) Math.floor(ox), (int) Math.floor(oy), (int) Math.floor(oz)));
        if (out == null) throw new IllegalArgumentException("out must not be null");
        StateTest stop = ScanSupport.test(stopOn);
        StateTest record = ScanSupport.test(recordHits);
        int distanceCap = maxDistance();
        double effective = maxDistance > distanceCap ? distanceCap : maxDistance;
        int hitsCap = maxPiercingHits();
        int effectiveHits = maxHits > hitsCap ? hitsCap : maxHits;
        int count = Raycasts.piercing(source, new RayMarcher(), ox, oy, oz, dx, dy, dz, effective, stop, record, effectiveHits, out);
        if (out.capped || maxDistance > distanceCap) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
        if (out.status == RaycastStatus.HIT) WDCMetrics.increment(WDCMetrics.Counter.RAYCAST_HITS);
        return count;
    }
}

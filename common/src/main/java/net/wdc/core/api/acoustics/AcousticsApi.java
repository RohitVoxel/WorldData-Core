package net.wdc.core.api.acoustics;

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
import net.wdc.core.world.voxel.Acoustics;
import net.wdc.core.world.voxel.RayMarcher;
import net.wdc.core.world.voxel.StateTest;
import net.wdc.core.world.voxel.VoxelSource;

public final class AcousticsApi {

    private static final String OPERATION = "acoustics (pass a WDCRegionSnapshot to run them from other threads)";

    public void probeRoom(Level level, double x, double y, double z, int rayCount, double maxDistance, RoomProbeResult out) {
        probe(ScanSupport.live(level, OPERATION), x, y, z, rayCount, maxDistance, null, out);
    }

    public void probeRoom(Level level, double x, double y, double z, int rayCount, double maxDistance, MaterialOverrides overrides, RoomProbeResult out) {
        probe(ScanSupport.live(level, OPERATION), x, y, z, rayCount, maxDistance, overrides, out);
    }

    public void probeRoom(WDCRegionSnapshot region, double x, double y, double z, int rayCount, double maxDistance, RoomProbeResult out) {
        probe(ScanSupport.snapshot(region), x, y, z, rayCount, maxDistance, null, out);
    }

    public void probeRoom(WDCRegionSnapshot region, double x, double y, double z, int rayCount, double maxDistance, MaterialOverrides overrides,
                          RoomProbeResult out) {
        probe(ScanSupport.snapshot(region), x, y, z, rayCount, maxDistance, overrides, out);
    }

    public void traceOcclusion(Level level, double sx, double sy, double sz, double lx, double ly, double lz, MaterialWeights weights, OcclusionResult out) {
        trace(ScanSupport.live(level, OPERATION), sx, sy, sz, lx, ly, lz, null, weights, null, out);
    }

    public void traceOcclusion(Level level, double sx, double sy, double sz, double lx, double ly, double lz, MaterialWeights weights,
                               MaterialOverrides overrides, OcclusionResult out) {
        trace(ScanSupport.live(level, OPERATION), sx, sy, sz, lx, ly, lz, null, weights, overrides, out);
    }

    public void traceOcclusion(Level level, double sx, double sy, double sz, double lx, double ly, double lz, BlockMatcher occluders,
                               MaterialWeights weights, OcclusionResult out) {
        trace(ScanSupport.live(level, OPERATION), sx, sy, sz, lx, ly, lz, occluders, weights, null, out);
    }

    public void traceOcclusion(Level level, double sx, double sy, double sz, double lx, double ly, double lz, BlockMatcher occluders,
                               MaterialWeights weights, MaterialOverrides overrides, OcclusionResult out) {
        trace(ScanSupport.live(level, OPERATION), sx, sy, sz, lx, ly, lz, occluders, weights, overrides, out);
    }

    public void traceOcclusion(WDCRegionSnapshot region, double sx, double sy, double sz, double lx, double ly, double lz, MaterialWeights weights,
                               OcclusionResult out) {
        trace(ScanSupport.snapshot(region), sx, sy, sz, lx, ly, lz, null, weights, null, out);
    }

    public void traceOcclusion(WDCRegionSnapshot region, double sx, double sy, double sz, double lx, double ly, double lz, MaterialWeights weights,
                               MaterialOverrides overrides, OcclusionResult out) {
        trace(ScanSupport.snapshot(region), sx, sy, sz, lx, ly, lz, null, weights, overrides, out);
    }

    public void traceOcclusion(WDCRegionSnapshot region, double sx, double sy, double sz, double lx, double ly, double lz, BlockMatcher occluders,
                               MaterialWeights weights, OcclusionResult out) {
        trace(ScanSupport.snapshot(region), sx, sy, sz, lx, ly, lz, occluders, weights, null, out);
    }

    public void traceOcclusion(WDCRegionSnapshot region, double sx, double sy, double sz, double lx, double ly, double lz, BlockMatcher occluders,
                               MaterialWeights weights, MaterialOverrides overrides, OcclusionResult out) {
        trace(ScanSupport.snapshot(region), sx, sy, sz, lx, ly, lz, occluders, weights, overrides, out);
    }

    public int maxRayCount() {
        return ScanLimits.acousticRays(WDCConfig.get().maxAcousticRayCount);
    }

    private void probe(VoxelSource source, double x, double y, double z, int rayCount, double maxDistance, MaterialOverrides overrides, RoomProbeResult out) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.ACOUSTIC_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(MonitorApi.PROBE_ROOM, WDCApiMonitor.posKey((int) Math.floor(x), (int) Math.floor(y), (int) Math.floor(z)));
        if (out == null) throw new IllegalArgumentException("out must not be null");
        ScanSupport.Rules rules = ScanSupport.rules();
        int distanceCap = ScanLimits.rayDistance(WDCConfig.get().maxRaycastDistance);
        double effective = maxDistance > distanceCap ? distanceCap : maxDistance;
        Acoustics.probeRoom(source, new RayMarcher(), x, y, z, rayCount, maxRayCount(), effective, rules.barrier, rules.acousticClass, ScanSupport.overrides(overrides), out);
        if (out.rayCountClamped || maxDistance > distanceCap) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
    }

    private void trace(VoxelSource source, double sx, double sy, double sz, double lx, double ly, double lz, BlockMatcher occluders,
                       MaterialWeights weights, MaterialOverrides overrides, OcclusionResult out) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.ACOUSTIC_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(MonitorApi.TRACE_OCCLUSION, WDCApiMonitor.posKey((int) Math.floor(sx), (int) Math.floor(sy), (int) Math.floor(sz)));
        if (out == null) throw new IllegalArgumentException("out must not be null");
        ScanSupport.Rules rules = ScanSupport.rules();
        StateTest occluder = occluders == null ? rules.solid : ScanSupport.test(occluders);
        int distanceCap = ScanLimits.rayDistance(WDCConfig.get().maxRaycastDistance);
        Acoustics.traceOcclusion(source, new RayMarcher(), sx, sy, sz, lx, ly, lz, distanceCap, occluder, rules.acousticClass,
                ScanSupport.weightsOrDefault(weights), ScanSupport.overrides(overrides), out);
        if (out.capped) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
    }
}

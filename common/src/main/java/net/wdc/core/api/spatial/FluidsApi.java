package net.wdc.core.api.spatial;

import net.minecraft.world.level.Level;
import net.wdc.core.api.request.WDCWaterInfo;
import net.wdc.core.api.snapshot.WDCRegionSnapshot;
import net.wdc.core.config.ScanLimits;
import net.wdc.core.config.WDCConfig;
import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.debug.WDCOps;
import net.wdc.core.debug.monitor.MonitorApi;
import net.wdc.core.debug.monitor.WDCApiMonitor;
import net.wdc.core.world.live.ScanSupport;
import net.wdc.core.world.voxel.Fluids;
import net.wdc.core.world.voxel.VoxelSource;

public final class FluidsApi {

    private static final String OPERATION = "fluid queries (pass a WDCRegionSnapshot to run them from other threads)";

    private static void enter(MonitorApi api, long key) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.SCAN_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(api, key);
    }

    public WDCWaterInfo fluidAt(Level level, int x, int y, int z) {
        return fluid(ScanSupport.live(level, OPERATION), x, y, z);
    }

    public WDCWaterInfo fluidAt(WDCRegionSnapshot region, int x, int y, int z) {
        return fluid(ScanSupport.snapshot(region), x, y, z);
    }

    private WDCWaterInfo fluid(VoxelSource source, int x, int y, int z) {
        enter(MonitorApi.FLUID_AT, WDCApiMonitor.posKey(x, y, z));
        int id = source.stateIdAt(x, y, z);
        if (id == VoxelSource.NULL_STATE) return WDCWaterInfo.NONE;
        return WDCWaterInfo.of(ScanSupport.rules().registry, id);
    }

    public void waterColumn(Level level, int x, int z, WaterColumn out) {
        column(ScanSupport.live(level, OPERATION), x, z, out);
    }

    public void waterColumn(WDCRegionSnapshot region, int x, int z, WaterColumn out) {
        column(ScanSupport.snapshot(region), x, z, out);
    }

    private void column(VoxelSource source, int x, int z, WaterColumn out) {
        enter(MonitorApi.WATER_COLUMN, WDCApiMonitor.chunkKey(x >> 4, z >> 4));
        if (out == null) throw new IllegalArgumentException("out must not be null");
        Fluids.waterColumn(source, x, z, ScanSupport.rules().fluid, out);
    }

    public void fluidCounts(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, FluidCounts out) {
        counts(ScanSupport.live(level, OPERATION), minX, minY, minZ, maxX, maxY, maxZ, out);
    }

    public void fluidCounts(WDCRegionSnapshot region, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, FluidCounts out) {
        counts(ScanSupport.snapshot(region), minX, minY, minZ, maxX, maxY, maxZ, out);
    }

    private void counts(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, FluidCounts out) {
        enter(MonitorApi.FLUID_COUNTS, WDCApiMonitor.posKey(minX, minY, minZ));
        if (out == null) throw new IllegalArgumentException("out must not be null");
        ScanSupport.checkBox(minX, minY, minZ, maxX, maxY, maxZ);
        Fluids.counts(source, minX, minY, minZ, maxX, maxY, maxZ, ScanSupport.rules().fluidKind, out);
    }

    public PoolMetrics measurePool(Level level, int x, int y, int z, PoolMetrics out) {
        return pool(ScanSupport.live(level, OPERATION), x, y, z, 0, out);
    }

    public PoolMetrics measurePool(Level level, int x, int y, int z, int maxVisited, PoolMetrics out) {
        return pool(ScanSupport.live(level, OPERATION), x, y, z, maxVisited, out);
    }

    public PoolMetrics measurePool(WDCRegionSnapshot region, int x, int y, int z, PoolMetrics out) {
        return pool(ScanSupport.snapshot(region), x, y, z, 0, out);
    }

    public PoolMetrics measurePool(WDCRegionSnapshot region, int x, int y, int z, int maxVisited, PoolMetrics out) {
        return pool(ScanSupport.snapshot(region), x, y, z, maxVisited, out);
    }

    private PoolMetrics pool(VoxelSource source, int x, int y, int z, int maxVisited, PoolMetrics out) {
        enter(MonitorApi.MEASURE_POOL, WDCApiMonitor.posKey(x, y, z));
        PoolMetrics target = out == null ? new PoolMetrics() : out;
        int cap = ScanLimits.floodVisited(WDCConfig.get().defaultFloodFillMaxVisited);
        int effective = maxVisited < 1 ? cap : Math.min(maxVisited, cap);
        if (maxVisited > cap) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
        Fluids.pool(source, ScanSupport.rules().registry, x, y, z, effective, target);
        if (target.capped) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
        return target;
    }
}

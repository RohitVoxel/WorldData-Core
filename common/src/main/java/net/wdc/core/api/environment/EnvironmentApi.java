package net.wdc.core.api.environment;

import net.minecraft.world.level.Level;
import net.wdc.core.api.snapshot.WDCRegionSnapshot;
import net.wdc.core.config.ScanLimits;
import net.wdc.core.config.WDCConfig;
import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.debug.WDCOps;
import net.wdc.core.debug.monitor.MonitorApi;
import net.wdc.core.debug.monitor.WDCApiMonitor;
import net.wdc.core.world.live.ScanSupport;
import net.wdc.core.world.voxel.Environment;
import net.wdc.core.world.voxel.RayMarcher;
import net.wdc.core.world.voxel.VoxelSource;

public final class EnvironmentApi {

    private static final String OPERATION = "environment queries (pass a WDCRegionSnapshot to run them from other threads)";

    private static void enter(MonitorApi api, long key) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.ENVIRONMENT_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(api, key);
    }

    public void surroundings(Level level, int x, int y, int z, int radius, SurroundingsSummary out) {
        around(ScanSupport.live(level, OPERATION), x, y, z, radius, out);
    }

    public void surroundings(WDCRegionSnapshot region, int x, int y, int z, int radius, SurroundingsSummary out) {
        around(ScanSupport.snapshot(region), x, y, z, radius, out);
    }

    private void around(VoxelSource source, int x, int y, int z, int radius, SurroundingsSummary out) {
        enter(MonitorApi.SURROUNDINGS, WDCApiMonitor.posKey(x, y, z));
        if (out == null) throw new IllegalArgumentException("out must not be null");
        ScanSupport.checkRadius(radius, "radius");
        Environment.surroundings(source, x, y, z, radius, ScanSupport.rules().surroundings, out);
    }

    public void precipitationSurfaceGrid(Level level, int x, int z, int radius, PrecipitationGrid out) {
        precipitation(ScanSupport.live(level, OPERATION), x, z, radius, out);
    }

    public void precipitationSurfaceGrid(WDCRegionSnapshot region, int x, int z, int radius, PrecipitationGrid out) {
        precipitation(ScanSupport.snapshot(region), x, z, radius, out);
    }

    private void precipitation(VoxelSource source, int x, int z, int radius, PrecipitationGrid out) {
        enter(MonitorApi.PRECIPITATION_GRID, WDCApiMonitor.chunkKey(x >> 4, z >> 4));
        ScanSupport.checkRadius(radius, "radius");
        Environment.precipitationGrid(source, x, z, radius, out);
    }

    public CaveStatus caveCheck(Level level, int x, int y, int z) {
        return cave(ScanSupport.live(level, OPERATION), x, y, z);
    }

    public CaveStatus caveCheck(WDCRegionSnapshot region, int x, int y, int z) {
        return cave(ScanSupport.snapshot(region), x, y, z);
    }

    private CaveStatus cave(VoxelSource source, int x, int y, int z) {
        enter(MonitorApi.CAVE_CHECK, WDCApiMonitor.posKey(x, y, z));
        return Environment.caveCheck(source, x, y, z, ScanSupport.rules().roofSolid);
    }

    public void measureEnclosure(Level level, int x, int y, int z, int maxRadius, EnclosureMetrics out) {
        enclosure(ScanSupport.live(level, OPERATION), x, y, z, maxRadius, defaultVisited(), out);
    }

    public void measureEnclosure(Level level, int x, int y, int z, int maxRadius, int maxVisited, EnclosureMetrics out) {
        enclosure(ScanSupport.live(level, OPERATION), x, y, z, maxRadius, maxVisited, out);
    }

    public void measureEnclosure(WDCRegionSnapshot region, int x, int y, int z, int maxRadius, EnclosureMetrics out) {
        enclosure(ScanSupport.snapshot(region), x, y, z, maxRadius, defaultVisited(), out);
    }

    public void measureEnclosure(WDCRegionSnapshot region, int x, int y, int z, int maxRadius, int maxVisited, EnclosureMetrics out) {
        enclosure(ScanSupport.snapshot(region), x, y, z, maxRadius, maxVisited, out);
    }

    private static int defaultVisited() {
        return ScanLimits.floodVisited(WDCConfig.get().defaultFloodFillMaxVisited);
    }

    private void enclosure(VoxelSource source, int x, int y, int z, int maxRadius, int maxVisited, EnclosureMetrics out) {
        enter(MonitorApi.MEASURE_ENCLOSURE, WDCApiMonitor.posKey(x, y, z));
        if (out == null) throw new IllegalArgumentException("out must not be null");
        ScanSupport.checkRadius(maxRadius, "maxRadius");
        int cap = defaultVisited();
        int effective = maxVisited > cap ? cap : maxVisited;
        if (maxVisited > cap) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
        ScanSupport.Rules rules = ScanSupport.rules();
        Environment.measureEnclosure(source, new RayMarcher(), x, y, z, maxRadius, effective, rules.solid, rules.passable, out);
        if (out.capped) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
    }

    public double skyExposure(Level level, int x, int y, int z, int radius) {
        return sky(ScanSupport.live(level, OPERATION), x, y, z, radius);
    }

    public double skyExposure(WDCRegionSnapshot region, int x, int y, int z, int radius) {
        return sky(ScanSupport.snapshot(region), x, y, z, radius);
    }

    private double sky(VoxelSource source, int x, int y, int z, int radius) {
        enter(MonitorApi.SKY_EXPOSURE, WDCApiMonitor.posKey(x, y, z));
        ScanSupport.checkRadius(radius, "radius");
        return Environment.skyExposure(source, x, y, z, radius);
    }

    public boolean isIndoors(Level level, int x, int y, int z) {
        return indoors(ScanSupport.live(level, OPERATION), x, y, z);
    }

    public boolean isIndoors(WDCRegionSnapshot region, int x, int y, int z) {
        return indoors(ScanSupport.snapshot(region), x, y, z);
    }

    private boolean indoors(VoxelSource source, int x, int y, int z) {
        enter(MonitorApi.IS_INDOORS, WDCApiMonitor.posKey(x, y, z));
        CaveStatus status = Environment.caveCheck(source, x, y, z, ScanSupport.rules().roofSolid);
        return status == CaveStatus.INDOORS_ROOF || status == CaveStatus.UNDERGROUND_CAVE;
    }

    public double solarExposure(Level level, int x, int y, int z) {
        return solar(ScanSupport.live(level, OPERATION), x, y, z);
    }

    public double solarExposure(WDCRegionSnapshot region, int x, int y, int z) {
        return solar(ScanSupport.snapshot(region), x, y, z);
    }

    private double solar(VoxelSource source, int x, int y, int z) {
        enter(MonitorApi.SOLAR_EXPOSURE, WDCApiMonitor.posKey(x, y, z));
        return Environment.solarExposure(source, ScanSupport.rules().registry, x, y, z);
    }
}

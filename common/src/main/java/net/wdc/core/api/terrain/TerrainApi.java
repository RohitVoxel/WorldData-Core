package net.wdc.core.api.terrain;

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
import net.wdc.core.world.voxel.Standing;
import net.wdc.core.world.voxel.StateTest;
import net.wdc.core.world.voxel.VoxelSource;

public final class TerrainApi {

    private static final String OPERATION = "terrain queries (pass a WDCRegionSnapshot to run them from other threads)";

    private static void enter(MonitorApi api, int x, int y, int z) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.SCAN_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(api, WDCApiMonitor.posKey(x, y, z));
    }

    private static int searchCap() {
        return ScanLimits.terrainRadius(WDCConfig.get().maxTerrainSearchRadius);
    }

    private static void checkTerrainRadius(int radius) {
        int cap = searchCap();
        if (radius < 0) throw new IllegalArgumentException("radius must not be negative but was " + radius);
        if (radius > cap) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
            throw new IllegalArgumentException("radius " + radius + " exceeds the configured maximum " + cap + " (maxTerrainSearchRadius)");
        }
    }

    public ZoneKind classifyZone(Level level, int x, int y, int z) {
        return zone(ScanSupport.live(level, OPERATION), x, y, z);
    }

    public ZoneKind classifyZone(WDCRegionSnapshot region, int x, int y, int z) {
        return zone(ScanSupport.snapshot(region), x, y, z);
    }

    private ZoneKind zone(VoxelSource source, int x, int y, int z) {
        enter(MonitorApi.CLASSIFY_ZONE, x, y, z);
        ScanSupport.Rules rules = ScanSupport.rules();
        return Standing.zone(source, x, y, z, rules.roofSolid, rules.fluidKind);
    }

    public FootprintMetrics analyzeFootprint(Level level, int minX, int minZ, int maxX, int maxZ, FootprintMetrics out) {
        return footprint(ScanSupport.live(level, OPERATION), minX, minZ, maxX, maxZ, out);
    }

    public FootprintMetrics analyzeFootprint(WDCRegionSnapshot region, int minX, int minZ, int maxX, int maxZ, FootprintMetrics out) {
        return footprint(ScanSupport.snapshot(region), minX, minZ, maxX, maxZ, out);
    }

    private FootprintMetrics footprint(VoxelSource source, int minX, int minZ, int maxX, int maxZ, FootprintMetrics out) {
        enter(MonitorApi.ANALYZE_FOOTPRINT, minX, 0, minZ);
        if (maxX < minX || maxZ < minZ) throw new IllegalArgumentException("the footprint is empty: min must not exceed max");
        long extent = searchCap() * 2L + 1L;
        if ((long) maxX - minX + 1 > extent || (long) maxZ - minZ + 1 > extent) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
            throw new IllegalArgumentException("each side of the footprint may be at most " + extent + " blocks (maxTerrainSearchRadius)");
        }
        FootprintMetrics target = out == null ? new FootprintMetrics() : out;
        ScanSupport.Rules rules = ScanSupport.rules();
        Standing.footprint(source, minX, minZ, maxX, maxZ, rules.fluid, rules.lava, target);
        return target;
    }

    public SiteResult findFlatSite(Level level, int centerX, int centerZ, int radius, int sizeX, int sizeZ, int maxHeightDelta, boolean allowFluid, SiteResult out) {
        return site(ScanSupport.live(level, OPERATION), centerX, centerZ, radius, sizeX, sizeZ, maxHeightDelta, allowFluid, out);
    }

    public SiteResult findFlatSite(WDCRegionSnapshot region, int centerX, int centerZ, int radius, int sizeX, int sizeZ, int maxHeightDelta, boolean allowFluid, SiteResult out) {
        return site(ScanSupport.snapshot(region), centerX, centerZ, radius, sizeX, sizeZ, maxHeightDelta, allowFluid, out);
    }

    private SiteResult site(VoxelSource source, int cx, int cz, int radius, int sizeX, int sizeZ, int maxDelta, boolean allowFluid, SiteResult out) {
        enter(MonitorApi.FIND_FLAT_SITE, cx, 0, cz);
        checkTerrainRadius(radius);
        SiteResult target = out == null ? new SiteResult() : out;
        Standing.flatSite(source, cx, cz, radius, sizeX, sizeZ, maxDelta, ScanSupport.rules().fluid, allowFluid, target);
        return target;
    }

    public ClearanceReport checkBoxClearance(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockMatcher obstruction, BlockMatcher support, ClearanceReport out) {
        return clearance(ScanSupport.live(level, OPERATION), minX, minY, minZ, maxX, maxY, maxZ, obstruction, support, out);
    }

    public ClearanceReport checkBoxClearance(WDCRegionSnapshot region, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockMatcher obstruction, BlockMatcher support, ClearanceReport out) {
        return clearance(ScanSupport.snapshot(region), minX, minY, minZ, maxX, maxY, maxZ, obstruction, support, out);
    }

    private ClearanceReport clearance(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockMatcher obstruction, BlockMatcher support, ClearanceReport out) {
        enter(MonitorApi.CHECK_BOX_CLEARANCE, minX, minY, minZ);
        ScanSupport.checkBox(minX, minY, minZ, maxX, maxY, maxZ);
        ClearanceReport target = out == null ? new ClearanceReport() : out;
        ScanSupport.Rules rules = ScanSupport.rules();
        StateTest blocked = obstruction == null ? rules.barrier : ScanSupport.test(obstruction);
        StateTest holds = support == null ? rules.solid : ScanSupport.test(support);
        Standing.clearance(source, minX, minY, minZ, maxX, maxY, maxZ, blocked, holds, target);
        return target;
    }

    public SurfaceSpot findSurface(Level level, int x, int z, SurfaceSpot out) {
        return surface(ScanSupport.live(level, OPERATION), x, z, out);
    }

    public SurfaceSpot findSurface(WDCRegionSnapshot region, int x, int z, SurfaceSpot out) {
        return surface(ScanSupport.snapshot(region), x, z, out);
    }

    private SurfaceSpot surface(VoxelSource source, int x, int z, SurfaceSpot out) {
        enter(MonitorApi.FIND_SURFACE, x, 0, z);
        SurfaceSpot target = out == null ? new SurfaceSpot() : out;
        ScanSupport.Rules rules = ScanSupport.rules();
        Standing.surface(source, x, z, rules.solid, rules.fluid, target);
        return target;
    }

    public SafeSpotResult findSafeSpot(Level level, int x, int y, int z, int radius, SafeSpotOptions options, SafeSpotResult out) {
        return safe(ScanSupport.live(level, OPERATION), x, y, z, radius, options, out);
    }

    public SafeSpotResult findSafeSpot(WDCRegionSnapshot region, int x, int y, int z, int radius, SafeSpotOptions options, SafeSpotResult out) {
        return safe(ScanSupport.snapshot(region), x, y, z, radius, options, out);
    }

    private SafeSpotResult safe(VoxelSource source, int x, int y, int z, int radius, SafeSpotOptions options, SafeSpotResult out) {
        enter(MonitorApi.FIND_SAFE_SPOT, x, y, z);
        ScanSupport.checkRadius(radius, "radius");
        SafeSpotOptions o = options == null ? SafeSpotOptions.defaults() : options;
        if (o.verticalRange < 0) throw new IllegalArgumentException("verticalRange must not be negative but was " + o.verticalRange);
        SafeSpotResult target = out == null ? new SafeSpotResult() : out;
        ScanSupport.Rules rules = ScanSupport.rules();
        StateTest floor = ScanSupport.orNot(rules.standFloor, o.extraHazards, true);
        StateTest body = ScanSupport.orNot(rules.standBody, o.extraHazards, true);
        Standing.safeSpot(source, x, y, z, radius, Math.min(o.verticalRange, 384), o.height, floor, body, target);
        return target;
    }
}

package net.wdc.core.api.maps;

import net.minecraft.world.level.Level;
import net.wdc.core.api.request.BlockMatcher;
import net.wdc.core.api.request.WDCHeightKind;
import net.wdc.core.api.snapshot.WDCRegionSnapshot;
import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.debug.WDCOps;
import net.wdc.core.debug.monitor.MonitorApi;
import net.wdc.core.debug.monitor.WDCApiMonitor;
import net.wdc.core.world.live.ScanSupport;
import net.wdc.core.world.voxel.StateTest;
import net.wdc.core.world.voxel.Surfaces;
import net.wdc.core.world.voxel.VoxelSource;

public final class MapsApi {

    private static final String OPERATION = "maps (pass a WDCRegionSnapshot to run them from other threads)";

    private static void enter(MonitorApi api, long key) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.MAP_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(api, key);
    }

    private static SurfaceOptions optionsOrDefault(SurfaceOptions options) {
        return options == null ? SurfaceOptions.DEFAULT : options;
    }

    public boolean chunkSurface(Level level, int chunkX, int chunkZ, ChunkSurfaceBuffer out) {
        return chunkSurface(level, chunkX, chunkZ, SurfaceOptions.DEFAULT, out);
    }

    public boolean chunkSurface(Level level, int chunkX, int chunkZ, SurfaceOptions options, ChunkSurfaceBuffer out) {
        return surface(ScanSupport.live(level, OPERATION), chunkX, chunkZ, options, out);
    }

    public boolean chunkSurface(WDCRegionSnapshot region, int chunkX, int chunkZ, SurfaceOptions options, ChunkSurfaceBuffer out) {
        return surface(ScanSupport.snapshot(region), chunkX, chunkZ, options, out);
    }

    private boolean surface(VoxelSource source, int chunkX, int chunkZ, SurfaceOptions options, ChunkSurfaceBuffer out) {
        enter(MonitorApi.CHUNK_SURFACE, WDCApiMonitor.chunkKey(chunkX, chunkZ));
        ScanSupport.Rules rules = ScanSupport.rules();
        return Surfaces.chunkSurface(source, chunkX, chunkZ, optionsOrDefault(options), rules.groundCover, rules.fluid, out);
    }

    public boolean chunkSlice(Level level, int chunkX, int chunkZ, int viewY, int maxScanDepth, ChunkSliceBuffer out) {
        return slice(ScanSupport.live(level, OPERATION), chunkX, chunkZ, viewY, maxScanDepth, out);
    }

    public boolean chunkSlice(WDCRegionSnapshot region, int chunkX, int chunkZ, int viewY, int maxScanDepth, ChunkSliceBuffer out) {
        return slice(ScanSupport.snapshot(region), chunkX, chunkZ, viewY, maxScanDepth, out);
    }

    private boolean slice(VoxelSource source, int chunkX, int chunkZ, int viewY, int maxScanDepth, ChunkSliceBuffer out) {
        enter(MonitorApi.CHUNK_SLICE, WDCApiMonitor.chunkKey(chunkX, chunkZ));
        return Surfaces.chunkSlice(source, chunkX, chunkZ, viewY, maxScanDepth, ScanSupport.rules().solid, out);
    }

    public int sliceStates(Level level, int chunkX, int chunkZ, SliceAxis axis, int coordinate, int[] out) {
        return states(ScanSupport.live(level, OPERATION), chunkX, chunkZ, axis, coordinate, out);
    }

    public int sliceStates(WDCRegionSnapshot region, int chunkX, int chunkZ, SliceAxis axis, int coordinate, int[] out) {
        return states(ScanSupport.snapshot(region), chunkX, chunkZ, axis, coordinate, out);
    }

    private int states(VoxelSource source, int chunkX, int chunkZ, SliceAxis axis, int coordinate, int[] out) {
        enter(MonitorApi.SLICE_STATES, WDCApiMonitor.chunkKey(chunkX, chunkZ));
        return Surfaces.sliceStates(source, chunkX, chunkZ, axis, coordinate, out);
    }

    public int heightGrid(Level level, int minX, int minZ, int maxX, int maxZ, int step, int[] outHeights, int[] outStateIds) {
        return heightGrid(level, minX, minZ, maxX, maxZ, step, WDCHeightKind.WORLD_SURFACE, outHeights, outStateIds);
    }

    public int heightGrid(Level level, int minX, int minZ, int maxX, int maxZ, int step, WDCHeightKind kind, int[] outHeights, int[] outStateIds) {
        return grid(ScanSupport.live(level, OPERATION), minX, minZ, maxX, maxZ, step, kind, outHeights, outStateIds);
    }

    public int heightGrid(WDCRegionSnapshot region, int minX, int minZ, int maxX, int maxZ, int step, WDCHeightKind kind, int[] outHeights, int[] outStateIds) {
        return grid(ScanSupport.snapshot(region), minX, minZ, maxX, maxZ, step, kind, outHeights, outStateIds);
    }

    private int grid(VoxelSource source, int minX, int minZ, int maxX, int maxZ, int step, WDCHeightKind kind, int[] outHeights, int[] outStateIds) {
        enter(MonitorApi.HEIGHT_GRID, WDCApiMonitor.chunkKey(minX >> 4, minZ >> 4));
        if (kind == null) throw new IllegalArgumentException("kind must not be null");
        return Surfaces.heightGrid(source, minX, minZ, maxX, maxZ, step, kind.kindIndex(), outHeights, outStateIds);
    }

    public int sampleLine(Level level, int x1, int z1, int x2, int z2, int step, LineSampleBuffer out) {
        return line(ScanSupport.live(level, OPERATION), x1, z1, x2, z2, step, out);
    }

    public int sampleLine(WDCRegionSnapshot region, int x1, int z1, int x2, int z2, int step, LineSampleBuffer out) {
        return line(ScanSupport.snapshot(region), x1, z1, x2, z2, step, out);
    }

    private int line(VoxelSource source, int x1, int z1, int x2, int z2, int step, LineSampleBuffer out) {
        enter(MonitorApi.SAMPLE_LINE, WDCApiMonitor.chunkKey(x1 >> 4, z1 >> 4));
        return Surfaces.sampleLine(source, x1, z1, x2, z2, step, out);
    }

    public int visitExposedFaces(Level level, int chunkX, int chunkZ, ExposedFaceVisitor visitor) {
        return exposed(ScanSupport.live(level, OPERATION), chunkX, chunkZ, null, visitor);
    }

    public int visitExposedFaces(Level level, int chunkX, int chunkZ, BlockMatcher solid, ExposedFaceVisitor visitor) {
        return exposed(ScanSupport.live(level, OPERATION), chunkX, chunkZ, solid, visitor);
    }

    public int visitExposedFaces(WDCRegionSnapshot region, int chunkX, int chunkZ, ExposedFaceVisitor visitor) {
        return exposed(ScanSupport.snapshot(region), chunkX, chunkZ, null, visitor);
    }

    public int visitExposedFaces(WDCRegionSnapshot region, int chunkX, int chunkZ, BlockMatcher solid, ExposedFaceVisitor visitor) {
        return exposed(ScanSupport.snapshot(region), chunkX, chunkZ, solid, visitor);
    }

    private int exposed(VoxelSource source, int chunkX, int chunkZ, BlockMatcher solid, ExposedFaceVisitor visitor) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.MAP_CALLS);
        boolean began = WDCApiMonitor.begin(MonitorApi.VISIT_EXPOSED_FACES, WDCApiMonitor.chunkKey(chunkX, chunkZ));
        try {
            StateTest test = solid == null ? ScanSupport.rules().solid : ScanSupport.test(solid);
            return Surfaces.visitExposedFaces(source, chunkX, chunkZ, test, visitor);
        } finally {
            WDCApiMonitor.end(began);
        }
    }

    public GridSize downsample(WDCRegionSnapshot region, int scale, int[] out) {
        if (region == null) throw new IllegalArgumentException("region must not be null");
        return voxels(ScanSupport.snapshot(region), region.minChunkX(), region.minChunkZ(), region.minChunkX() + region.side() - 1,
                region.minChunkZ() + region.side() - 1, scale, out);
    }

    public GridSize downsample(Level level, int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ, int scale, int[] out) {
        return voxels(ScanSupport.live(level, OPERATION), minChunkX, minChunkZ, maxChunkX, maxChunkZ, scale, out);
    }

    private GridSize voxels(VoxelSource source, int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ, int scale, int[] out) {
        enter(MonitorApi.DOWNSAMPLE, WDCApiMonitor.chunkKey(minChunkX, minChunkZ));
        return Surfaces.downsampleVoxels(source, minChunkX, minChunkZ, maxChunkX, maxChunkZ, scale, ScanSupport.rules().airLike, out);
    }

    public GridSize downsampleHeights(WDCRegionSnapshot region, WDCHeightKind kind, int scale, int[] out) {
        if (region == null) throw new IllegalArgumentException("region must not be null");
        return heights(ScanSupport.snapshot(region), region.minChunkX(), region.minChunkZ(), region.minChunkX() + region.side() - 1,
                region.minChunkZ() + region.side() - 1, kind, scale, out);
    }

    public GridSize downsampleHeights(Level level, int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ, WDCHeightKind kind, int scale, int[] out) {
        return heights(ScanSupport.live(level, OPERATION), minChunkX, minChunkZ, maxChunkX, maxChunkZ, kind, scale, out);
    }

    private GridSize heights(VoxelSource source, int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ, WDCHeightKind kind, int scale, int[] out) {
        enter(MonitorApi.DOWNSAMPLE_HEIGHTS, WDCApiMonitor.chunkKey(minChunkX, minChunkZ));
        if (kind == null) throw new IllegalArgumentException("kind must not be null");
        return Surfaces.downsampleHeights(source, minChunkX, minChunkZ, maxChunkX, maxChunkZ, kind.kindIndex(), scale, out);
    }
}

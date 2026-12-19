package net.wdc.core.api.spatial;

import net.wdc.core.api.request.WDCBlockFilter;
import net.wdc.core.api.request.WDCBlockMatch;
import net.wdc.core.api.request.WDCChunkResult;
import net.wdc.core.api.request.BlockMatcher;
import net.wdc.core.api.request.WDCColumn;
import net.wdc.core.api.request.WDCMaterial;
import net.wdc.core.api.request.BlockVisitor;
import net.wdc.core.api.snapshot.WDCRegionSnapshot;
import net.wdc.core.config.ScanLimits;
import net.wdc.core.config.WDCConfig;
import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.debug.WDCOps;
import net.wdc.core.world.live.ScanSupport;
import net.wdc.core.world.voxel.Composition;
import net.wdc.core.world.voxel.Scans;
import net.wdc.core.world.voxel.StateTest;
import net.wdc.core.world.voxel.VoxelSource;
import net.minecraft.world.level.Level;
import net.wdc.core.debug.monitor.MonitorApi;
import net.wdc.core.debug.monitor.WDCApiMonitor;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;

import java.util.ArrayList;
import java.util.List;



public final class SpatialApi {

    public static final int MAX_CHUNKS_PER_CALL = 1024;
    public static final int MAX_RADIUS = 192;
    public static final int MAX_Y_SPAN = 4096;
    public static final int MAX_COORDINATE = 30_000_000;
    public static final int MAX_CELL_SIZE = 512;
    public static final int MAX_CELLS = 16_384;
    public static final int MAX_AIR_MATCHES = 1_048_576;

    private static final WDCMaterial[] MATERIALS = WDCMaterial.values();
    private static final WDCMaterial[] BY_INTERNAL = mapInternalMaterials();

    private static WDCMaterial[] mapInternalMaterials() {
        net.wdc.core.world.material.WDCMaterial[] internal = net.wdc.core.world.material.WDCMaterial.values();
        WDCMaterial[] out = new WDCMaterial[internal.length];
        for (int i = 0; i < internal.length; i++) out[i] = WDCMaterial.valueOf(internal[i].name());
        return out;
    }

    private final ChunkReader reader;
    private final ChunkReader peekReader;
    private final GlobalBlockStateRegistry registry;

    public SpatialApi(ChunkReader reader, ChunkReader peekReader, GlobalBlockStateRegistry registry) {
        if (reader == null) throw new IllegalArgumentException("reader must not be null");
        if (peekReader == null) throw new IllegalArgumentException("peekReader must not be null");
        if (registry == null) throw new IllegalArgumentException("registry must not be null");
        this.reader = reader;
        this.peekReader = peekReader;
        this.registry = registry;
    }

    public SpatialApi peeking() {
        return new SpatialApi(peekReader, peekReader, registry);
    }

    public WDCRegionSummary summarizeBox(String dimensionId, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        boolean watched = WDCApiMonitor.enabled && WDCApiMonitor.begin(MonitorApi.SUMMARIZE_BOX, WDCApiMonitor.posKey(minX, minY, minZ));
        try {
            return summarize(dimensionId, boxRegion(minX, minY, minZ, maxX, maxY, maxZ));
        } finally {
            WDCApiMonitor.end(watched);
        }
    }

    public WDCRegionSummary summarizeSphere(String dimensionId, int centerX, int centerY, int centerZ, int radius) {
        boolean watched = WDCApiMonitor.enabled && WDCApiMonitor.begin(MonitorApi.SUMMARIZE_SPHERE, WDCApiMonitor.posKey(centerX, centerY, centerZ));
        try {
            return summarize(dimensionId, sphereRegion(centerX, centerY, centerZ, radius));
        } finally {
            WDCApiMonitor.end(watched);
        }
    }

    public WDCVisitResult visitBox(String dimensionId, int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                                     WDCBlockFilter filter, BlockVisitor visitor) {
        boolean watched = WDCApiMonitor.enabled && WDCApiMonitor.begin(MonitorApi.VISIT_BOX, WDCApiMonitor.posKey(minX, minY, minZ));
        try {
            return visit(dimensionId, boxRegion(minX, minY, minZ, maxX, maxY, maxZ), filter, watched ? WDCApiMonitor.guard(visitor) : visitor);
        } finally {
            WDCApiMonitor.end(watched);
        }
    }

    public WDCVisitResult visitSphere(String dimensionId, int centerX, int centerY, int centerZ, int radius,
                                        WDCBlockFilter filter, BlockVisitor visitor) {
        boolean watched = WDCApiMonitor.enabled && WDCApiMonitor.begin(MonitorApi.VISIT_SPHERE, WDCApiMonitor.posKey(centerX, centerY, centerZ));
        try {
            return visit(dimensionId, sphereRegion(centerX, centerY, centerZ, radius), filter, watched ? WDCApiMonitor.guard(visitor) : visitor);
        } finally {
            WDCApiMonitor.end(watched);
        }
    }

    public boolean hasAirBlock(String dimensionId, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        boolean watched = WDCApiMonitor.enabled && WDCApiMonitor.begin(MonitorApi.SPATIAL_HAS_AIR_BLOCK, WDCApiMonitor.posKey(minX, minY, minZ));
        try {
            requireDimension(dimensionId);
            SpatialRegion region = boxRegion(minX, minY, minZ, maxX, maxY, maxZ);
            boolean[] found = new boolean[1];
            forEachChunk(dimensionId, region, (result, chunkX, chunkZ) -> {
                found[0] = result.countAirBox(minX, minY, minZ, maxX, maxY, maxZ) > 0;
                return !found[0];
            });
            return found[0];
        } finally {
            WDCApiMonitor.end(watched);
        }
    }

    public long countAirBlocks(String dimensionId, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        boolean watched = WDCApiMonitor.enabled && WDCApiMonitor.begin(MonitorApi.SPATIAL_COUNT_AIR_BLOCKS, WDCApiMonitor.posKey(minX, minY, minZ));
        try {
            requireDimension(dimensionId);
            SpatialRegion region = boxRegion(minX, minY, minZ, maxX, maxY, maxZ);
            long[] total = new long[1];
            forEachChunk(dimensionId, region, (result, chunkX, chunkZ) -> {
                total[0] += result.countAirBox(minX, minY, minZ, maxX, maxY, maxZ);
                return true;
            });
            return total[0];
        } finally {
            WDCApiMonitor.end(watched);
        }
    }

    public List<WDCBlockMatch> findAirBlocks(String dimensionId, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int maxMatches) {
        boolean watched = WDCApiMonitor.enabled && WDCApiMonitor.begin(MonitorApi.SPATIAL_FIND_AIR_BLOCKS, WDCApiMonitor.posKey(minX, minY, minZ));
        try {
            requireDimension(dimensionId);
            if (maxMatches < 1 || maxMatches > MAX_AIR_MATCHES) {
                throw new IllegalArgumentException("maxMatches must be 1.." + MAX_AIR_MATCHES + " but was " + maxMatches);
            }
            SpatialRegion region = boxRegion(minX, minY, minZ, maxX, maxY, maxZ);
            List<WDCBlockMatch> out = new ArrayList<>();
            forEachChunk(dimensionId, region, (result, chunkX, chunkZ) -> {
                result.scanAirBox(minX, minY, minZ, maxX, maxY, maxZ, (x, y, z, stateId, blockId) -> {
                    out.add(new WDCBlockMatch(x, y, z, blockId));
                    return out.size() < maxMatches;
                });
                return out.size() < maxMatches;
            });
            return out;
        } finally {
            WDCApiMonitor.end(watched);
        }
    }

    public WDCVisitResult visitAirBlocks(String dimensionId, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockVisitor visitor) {
        boolean watched = WDCApiMonitor.enabled && WDCApiMonitor.begin(MonitorApi.SPATIAL_VISIT_AIR_BLOCKS, WDCApiMonitor.posKey(minX, minY, minZ));
        try {
            requireDimension(dimensionId);
            if (visitor == null) throw new IllegalArgumentException("visitor must not be null");
            SpatialRegion region = boxRegion(minX, minY, minZ, maxX, maxY, maxZ);
            BlockVisitor guarded = watched ? WDCApiMonitor.guard(visitor) : visitor;
            int[] visited = new int[1];
            boolean[] stop = new boolean[1];
            WDCCoverage coverage = forEachChunk(dimensionId, region, (result, chunkX, chunkZ) -> {
                result.scanAirBox(minX, minY, minZ, maxX, maxY, maxZ, (x, y, z, stateId, blockId) -> {
                    visited[0]++;
                    if (!guarded.visit(x, y, z, stateId, blockId)) {
                        stop[0] = true;
                        return false;
                    }
                    return true;
                });
                return !stop[0];
            });
            return new WDCVisitResult(visited[0], stop[0], coverage);
        } finally {
            WDCApiMonitor.end(watched);
        }
    }

    public WDCVisitResult visitColumn(String dimensionId, int x, int z, int minY, int maxY, BlockVisitor visitor) {
        boolean watched = WDCApiMonitor.enabled && WDCApiMonitor.begin(MonitorApi.VISIT_COLUMN, WDCApiMonitor.posKey(x, minY, z));
        try {
            return columnVisit(dimensionId, x, z, minY, maxY, watched ? WDCApiMonitor.guard(visitor) : visitor);
        } finally {
            WDCApiMonitor.end(watched);
        }
    }

    private WDCVisitResult columnVisit(String dimensionId, int x, int z, int minY, int maxY, BlockVisitor visitor) {
        requireDimension(dimensionId);
        if (visitor == null) throw new IllegalArgumentException("visitor must not be null");
        requireCoordinate(x, "x");
        requireCoordinate(z, "z");
        requireYRange(minY, maxY);

        Tally tally = new Tally();
        WDCChunkResult result = reader.read(dimensionId, x >> 4, z >> 4);
        tally.add(result);
        int visited = 0;
        boolean stopped = false;
        if (result.isUsable()) {
            int outcome = result.scanBox(BlockMatcher.all(), x, minY, z, x, maxY, z, visitor);
            stopped = outcome < 0;
            visited = Math.abs(outcome);
        }
        return new WDCVisitResult(visited, stopped, tally.done());
    }

    public WDCGridSample sampleGrid(String dimensionId, int minX, int minZ, int maxX, int maxZ, int cellSize) {
        boolean watched = WDCApiMonitor.enabled && WDCApiMonitor.begin(MonitorApi.SAMPLE_GRID, WDCApiMonitor.posKey(minX, cellSize, minZ));
        try {
            return gridSample(dimensionId, minX, minZ, maxX, maxZ, cellSize);
        } finally {
            WDCApiMonitor.end(watched);
        }
    }

    private WDCGridSample gridSample(String dimensionId, int minX, int minZ, int maxX, int maxZ, int cellSize) {
        requireDimension(dimensionId);
        requireCoordinate(minX, "minX");
        requireCoordinate(maxX, "maxX");
        requireCoordinate(minZ, "minZ");
        requireCoordinate(maxZ, "maxZ");
        if (minX > maxX || minZ > maxZ) throw new IllegalArgumentException("min must not exceed max");
        if (cellSize < 1 || cellSize > MAX_CELL_SIZE) {
            throw new IllegalArgumentException("cellSize must be 1.." + MAX_CELL_SIZE + " but was " + cellSize);
        }

        int cellMinX = Math.floorDiv(minX, cellSize);
        int cellMinZ = Math.floorDiv(minZ, cellSize);
        int cellsX = Math.floorDiv(maxX, cellSize) - cellMinX + 1;
        int cellsZ = Math.floorDiv(maxZ, cellSize) - cellMinZ + 1;
        if ((long) cellsX * cellsZ > MAX_CELLS) {
            throw new IllegalArgumentException("grid would have " + ((long) cellsX * cellsZ) + " cells; the limit is " + MAX_CELLS);
        }
        int originX = cellMinX * cellSize;
        int originZ = cellMinZ * cellSize;
        SpatialRegion span = SpatialRegion.box(originX, 0, originZ,
                originX + cellsX * cellSize - 1, 0, originZ + cellsZ * cellSize - 1);
        checkChunkCount(span);

        GridSampler sampler = GridSampler.acquire(originX, originZ, cellsX, cellsZ, cellSize);
        try {
            WDCCoverage coverage = forEachChunk(dimensionId, span, (result, chunkX, chunkZ) -> {
                WDCColumn column = result.column();
                if (column != null) sampler.addChunk(chunkX, chunkZ, column.heightsTable());
                return true;
            });
            return new WDCGridSample(coverage, cellSize, originX, originZ, cellsX, cellsZ, sampler.finish());
        } finally {
            sampler.release();
        }
    }

    private WDCRegionSummary summarize(String dimensionId, SpatialRegion region) {
        requireDimension(dimensionId);
        int[] byOrdinal = new int[BY_INTERNAL.length];
        long[] volume = new long[1];
        WDCChunkResult.Region shape = region.isBox() ? null : region::contains;
        WDCCoverage coverage = forEachChunk(dimensionId, region, (result, chunkX, chunkZ) -> {
            volume[0] += region.voxelsInChunk(chunkX, chunkZ);
            result.tallyMaterials(region.minX, region.minY, region.minZ, region.maxX, region.maxY, region.maxZ, byOrdinal, shape);
            return true;
        });
        long[] counts = new long[MATERIALS.length];
        long nonAir = 0L;
        for (int i = 0; i < byOrdinal.length; i++) {
            WDCMaterial material = BY_INTERNAL[i];
            if (material == WDCMaterial.AIR) continue;
            counts[material.ordinal()] += byOrdinal[i];
            nonAir += byOrdinal[i];
        }
        counts[WDCMaterial.AIR.ordinal()] = Math.max(0L, volume[0] - nonAir);
        return new WDCRegionSummary(coverage, volume[0], counts);
    }

    private WDCVisitResult visit(String dimensionId, SpatialRegion region, WDCBlockFilter filter, BlockVisitor visitor) {
        requireDimension(dimensionId);
        if (visitor == null) throw new IllegalArgumentException("visitor must not be null");
        BlockMatcher matcher = filter == null ? BlockMatcher.all() : filter.matcher();
        boolean exact = region.isBox();
        int[] visited = new int[1];
        boolean[] stop = new boolean[1];
        WDCCoverage coverage = forEachChunk(dimensionId, region, (result, chunkX, chunkZ) -> {
            result.scanBox(matcher, region.minX, region.minY, region.minZ, region.maxX, region.maxY, region.maxZ,
                    (x, y, z, stateId, blockId) -> {
                        if (!exact && !region.contains(x, y, z)) return true;
                        visited[0]++;
                        if (!visitor.visit(x, y, z, stateId, blockId)) {
                            stop[0] = true;
                            return false;
                        }
                        return true;
                    });
            return !stop[0];
        });
        return new WDCVisitResult(visited[0], stop[0], coverage);
    }

    private interface ChunkSink {
        boolean accept(WDCChunkResult result, int chunkX, int chunkZ);
    }

    private WDCCoverage forEachChunk(String dimensionId, SpatialRegion region, ChunkSink sink) {
        Tally tally = new Tally();
        outer:
        for (int chunkZ = region.minChunkZ(); chunkZ <= region.maxChunkZ(); chunkZ++) {
            for (int chunkX = region.minChunkX(); chunkX <= region.maxChunkX(); chunkX++) {
                WDCChunkResult result = reader.read(dimensionId, chunkX, chunkZ);
                tally.add(result);
                if (result != null && result.isUsable() && !sink.accept(result, chunkX, chunkZ)) break outer;
            }
        }
        return tally.done();
    }

    private static final class Tally {
        private int chunks;
        private int live;

        void add(WDCChunkResult result) {
            chunks++;
            if (result != null && result.isUsable()) live++;
        }

        WDCCoverage done() {
            return new WDCCoverage(chunks, live, chunks - live);
        }
    }

    private static SpatialRegion boxRegion(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        requireCoordinate(minX, "minX");
        requireCoordinate(maxX, "maxX");
        requireCoordinate(minZ, "minZ");
        requireCoordinate(maxZ, "maxZ");
        if (minX > maxX || minZ > maxZ) throw new IllegalArgumentException("min must not exceed max");
        requireYRange(minY, maxY);
        SpatialRegion region = SpatialRegion.box(minX, minY, minZ, maxX, maxY, maxZ);
        checkChunkCount(region);
        return region;
    }

    private static SpatialRegion sphereRegion(int centerX, int centerY, int centerZ, int radius) {
        requireCoordinate(centerX, "centerX");
        requireCoordinate(centerY, "centerY");
        requireCoordinate(centerZ, "centerZ");
        if (radius < 0 || radius > MAX_RADIUS) {
            throw new IllegalArgumentException("radius must be 0.." + MAX_RADIUS + " but was " + radius);
        }
        SpatialRegion region = SpatialRegion.sphere(centerX, centerY, centerZ, radius);
        checkChunkCount(region);
        return region;
    }

    private static void checkChunkCount(SpatialRegion region) {
        long chunks = region.chunkCount();
        if (chunks > MAX_CHUNKS_PER_CALL) {
            throw new IllegalArgumentException("region spans " + chunks + " chunks; the limit is " + MAX_CHUNKS_PER_CALL + " per call");
        }
    }

    private static void requireDimension(String dimensionId) {
        if (dimensionId == null || dimensionId.isBlank()) throw new IllegalArgumentException("dimensionId must not be blank");
    }

    private static void requireCoordinate(int value, String name) {
        if (value < -MAX_COORDINATE || value > MAX_COORDINATE) {
            throw new IllegalArgumentException(name + " must be within +-" + MAX_COORDINATE + " but was " + value);
        }
    }

    private static void requireYRange(int minY, int maxY) {
        requireCoordinate(minY, "minY");
        requireCoordinate(maxY, "maxY");
        if (minY > maxY) throw new IllegalArgumentException("minY must not exceed maxY");
        if ((long) maxY - minY + 1L > MAX_Y_SPAN) {
            throw new IllegalArgumentException("y span must be at most " + MAX_Y_SPAN);
        }
    }

    private static final String SCAN_OPERATION = "spatial scans (pass a WDCRegionSnapshot to run them from other threads)";

    public WDCVisitResult scanSphereNearestFirst(Level level, int centerX, int centerY, int centerZ, int radius, BlockMatcher matcher, SphereVisitor visitor) {
        return sphere(ScanSupport.live(level, SCAN_OPERATION), centerX, centerY, centerZ, radius, matcher, defaultMatches(), visitor);
    }

    public WDCVisitResult scanSphereNearestFirst(Level level, int centerX, int centerY, int centerZ, int radius, BlockMatcher matcher, int maxMatches,
                                                 SphereVisitor visitor) {
        return sphere(ScanSupport.live(level, SCAN_OPERATION), centerX, centerY, centerZ, radius, matcher, maxMatches, visitor);
    }

    public WDCVisitResult scanSphereNearestFirst(WDCRegionSnapshot region, int centerX, int centerY, int centerZ, int radius, BlockMatcher matcher,
                                                 SphereVisitor visitor) {
        return sphere(ScanSupport.snapshot(region), centerX, centerY, centerZ, radius, matcher, defaultMatches(), visitor);
    }

    public WDCVisitResult scanSphereNearestFirst(WDCRegionSnapshot region, int centerX, int centerY, int centerZ, int radius, BlockMatcher matcher,
                                                 int maxMatches, SphereVisitor visitor) {
        return sphere(ScanSupport.snapshot(region), centerX, centerY, centerZ, radius, matcher, maxMatches, visitor);
    }

    private static int defaultMatches() {
        return ScanLimits.floodVisited(WDCConfig.get().defaultFloodFillMaxVisited);
    }

    private static int clampMatches(int requested) {
        int cap = defaultMatches();
        if (requested > cap) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
            return cap;
        }
        return requested;
    }

    private WDCVisitResult sphere(VoxelSource source, int cx, int cy, int cz, int radius, BlockMatcher matcher, int maxMatches, SphereVisitor visitor) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.SCAN_CALLS);
        boolean began = WDCApiMonitor.begin(MonitorApi.SCAN_SPHERE_NEAREST_FIRST, WDCApiMonitor.posKey(cx, cy, cz));
        try {
            ScanSupport.checkRadius(radius, "radius");
            StateTest test = ScanSupport.test(matcher);
            Scans.SphereStats stats = new Scans.SphereStats();
            Scans.sphereNearestFirst(source, cx, cy, cz, radius, test, clampMatches(maxMatches), visitor, stats);
            if (stats.limited) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
            return new WDCVisitResult(stats.matches, stats.stopped, coverage(source, cx - radius, cz - radius, cx + radius, cz + radius));
        } finally {
            WDCApiMonitor.end(began);
        }
    }

    public WDCVisitResult findBorderTransitions(Level level, int chunkX, int chunkZ, BlockMatcher a, BlockMatcher b, BorderVisitor visitor) {
        return border(ScanSupport.live(level, SCAN_OPERATION), chunkX, chunkZ, a, b, visitor);
    }

    public WDCVisitResult findBorderTransitions(WDCRegionSnapshot region, int chunkX, int chunkZ, BlockMatcher a, BlockMatcher b, BorderVisitor visitor) {
        return border(ScanSupport.snapshot(region), chunkX, chunkZ, a, b, visitor);
    }

    private WDCVisitResult border(VoxelSource source, int chunkX, int chunkZ, BlockMatcher a, BlockMatcher b, BorderVisitor visitor) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.SCAN_CALLS);
        boolean began = WDCApiMonitor.begin(MonitorApi.FIND_BORDER_TRANSITIONS, WDCApiMonitor.chunkKey(chunkX, chunkZ));
        try {
            int found = Scans.borderTransitions(source, chunkX, chunkZ, ScanSupport.test(a), ScanSupport.test(b), visitor);
            int baseX = chunkX << 4;
            int baseZ = chunkZ << 4;
            return new WDCVisitResult(Math.abs(found), found < 0, coverage(source, baseX, baseZ, baseX + 15, baseZ + 15));
        } finally {
            WDCApiMonitor.end(began);
        }
    }

    public WDCComposition composition(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, WDCComposition out) {
        return tally(ScanSupport.live(level, SCAN_OPERATION), minX, minY, minZ, maxX, maxY, maxZ, out);
    }

    public WDCComposition composition(WDCRegionSnapshot region, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, WDCComposition out) {
        return tally(ScanSupport.snapshot(region), minX, minY, minZ, maxX, maxY, maxZ, out);
    }

    private WDCComposition tally(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, WDCComposition out) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.SCAN_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(MonitorApi.COMPOSITION, WDCApiMonitor.posKey(minX, minY, minZ));
        ScanSupport.checkBox(minX, minY, minZ, maxX, maxY, maxZ);
        WDCComposition target = out == null ? new WDCComposition() : out;
        Composition.tally(source, minX, minY, minZ, maxX, maxY, maxZ, target);
        return target;
    }

    public DiffSummary diff(Level level, WDCRegionSnapshot before, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, DiffVisitor visitor) {
        return SpatialOps.diff(ScanSupport.live(level, SpatialOps.OPERATION), ScanSupport.snapshot(before), minX, minY, minZ, maxX, maxY, maxZ, true, visitor);
    }

    public DiffSummary diff(Level level, WDCRegionSnapshot before, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, boolean ignoreAirVariants, DiffVisitor visitor) {
        return SpatialOps.diff(ScanSupport.live(level, SpatialOps.OPERATION), ScanSupport.snapshot(before), minX, minY, minZ, maxX, maxY, maxZ, ignoreAirVariants, visitor);
    }

    public DiffSummary diff(WDCRegionSnapshot a, WDCRegionSnapshot b, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, DiffVisitor visitor) {
        return SpatialOps.diff(ScanSupport.snapshot(a), ScanSupport.snapshot(b), minX, minY, minZ, maxX, maxY, maxZ, true, visitor);
    }

    public DiffSummary diff(WDCRegionSnapshot a, WDCRegionSnapshot b, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, boolean ignoreAirVariants, DiffVisitor visitor) {
        return SpatialOps.diff(ScanSupport.snapshot(a), ScanSupport.snapshot(b), minX, minY, minZ, maxX, maxY, maxZ, ignoreAirVariants, visitor);
    }

    public DiffSummary diff(Level level, WDCRegionPalette pattern, DiffVisitor visitor) {
        return SpatialOps.diffPalette(ScanSupport.live(level, SpatialOps.OPERATION), pattern, true, visitor);
    }

    public DiffSummary diff(WDCRegionSnapshot region, WDCRegionPalette pattern, DiffVisitor visitor) {
        return SpatialOps.diffPalette(ScanSupport.snapshot(region), pattern, true, visitor);
    }

    public WDCMaterialTally tallyMaterials(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, boolean includeAir, WDCMaterialTally out) {
        return SpatialOps.tally(ScanSupport.live(level, SpatialOps.OPERATION), minX, minY, minZ, maxX, maxY, maxZ, includeAir, out);
    }

    public WDCMaterialTally tallyMaterials(WDCRegionSnapshot region, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, boolean includeAir, WDCMaterialTally out) {
        return SpatialOps.tally(ScanSupport.snapshot(region), minX, minY, minZ, maxX, maxY, maxZ, includeAir, out);
    }

    public NextMatch findNextMatching(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockMatcher matcher, long fromIndex, NextMatch out) {
        return SpatialOps.findNext(ScanSupport.live(level, SpatialOps.OPERATION), minX, minY, minZ, maxX, maxY, maxZ, matcher, fromIndex, out);
    }

    public NextMatch findNextMatching(WDCRegionSnapshot region, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockMatcher matcher, long fromIndex, NextMatch out) {
        return SpatialOps.findNext(ScanSupport.snapshot(region), minX, minY, minZ, maxX, maxY, maxZ, matcher, fromIndex, out);
    }

    public ScanCursor resumableCursor(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockMatcher matcher) {
        return SpatialOps.cursor(minX, minY, minZ, maxX, maxY, maxZ, matcher);
    }

    public ScanStep advanceCursor(Level level, ScanCursor cursor, long maxReads, int maxMatches, StateVisitor visitor, ScanStep out) {
        return SpatialOps.advance(ScanSupport.live(level, SpatialOps.OPERATION), cursor, maxReads, maxMatches, visitor, out);
    }

    public ScanStep advanceCursor(WDCRegionSnapshot region, ScanCursor cursor, long maxReads, int maxMatches, StateVisitor visitor, ScanStep out) {
        return SpatialOps.advance(ScanSupport.snapshot(region), cursor, maxReads, maxMatches, visitor, out);
    }

    public WDCVisitResult scanShape(Level level, ScanShape shape, BlockMatcher matcher, StateVisitor visitor) {
        return SpatialOps.shape(ScanSupport.live(level, SpatialOps.OPERATION), shape, matcher, visitor);
    }

    public WDCVisitResult scanShape(WDCRegionSnapshot region, ScanShape shape, BlockMatcher matcher, StateVisitor visitor) {
        return SpatialOps.shape(ScanSupport.snapshot(region), shape, matcher, visitor);
    }

    public WDCRegionPalette captureRegionPalette(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        return SpatialOps.capture(ScanSupport.live(level, SpatialOps.OPERATION), minX, minY, minZ, maxX, maxY, maxZ);
    }

    public WDCRegionPalette captureRegionPalette(WDCRegionSnapshot region, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        return SpatialOps.capture(ScanSupport.snapshot(region), minX, minY, minZ, maxX, maxY, maxZ);
    }

    public FloodResult floodFill(Level level, int x, int y, int z, BlockMatcher pass, int connectivity, int maxVisited, FloodVisitor visitor, FloodResult out) {
        return SpatialOps.flood(ScanSupport.live(level, SpatialOps.OPERATION), x, y, z, pass, connectivity, maxVisited, visitor, out, MonitorApi.FLOOD_FILL);
    }

    public FloodResult floodFill(WDCRegionSnapshot region, int x, int y, int z, BlockMatcher pass, int connectivity, int maxVisited, FloodVisitor visitor, FloodResult out) {
        return SpatialOps.flood(ScanSupport.snapshot(region), x, y, z, pass, connectivity, maxVisited, visitor, out, MonitorApi.FLOOD_FILL);
    }

    public FloodResult floodFillVein(Level level, int x, int y, int z, BlockMatcher ore, int maxVisited, FloodResult out) {
        return SpatialOps.flood(ScanSupport.live(level, SpatialOps.OPERATION), x, y, z, ore, FloodResult.CORNERS, maxVisited, null, out, MonitorApi.FLOOD_FILL_VEIN);
    }

    public FloodResult floodFillVein(WDCRegionSnapshot region, int x, int y, int z, BlockMatcher ore, int maxVisited, FloodResult out) {
        return SpatialOps.flood(ScanSupport.snapshot(region), x, y, z, ore, FloodResult.CORNERS, maxVisited, null, out, MonitorApi.FLOOD_FILL_VEIN);
    }

    public FloodResult findFluidDrainOrder(Level level, int x, int y, int z, boolean sourcesOnly, int maxVisited, FloodResult out) {
        return SpatialOps.drain(ScanSupport.live(level, SpatialOps.OPERATION), x, y, z, sourcesOnly, maxVisited, out);
    }

    public FloodResult findFluidDrainOrder(WDCRegionSnapshot region, int x, int y, int z, boolean sourcesOnly, int maxVisited, FloodResult out) {
        return SpatialOps.drain(ScanSupport.snapshot(region), x, y, z, sourcesOnly, maxVisited, out);
    }

    public StructureReport scanConnectedStructure(Level level, int x, int y, int z, BlockMatcher members, int connectivity, int maxVisited, StructureReport out) {
        return SpatialOps.structure(ScanSupport.live(level, SpatialOps.OPERATION), x, y, z, members, connectivity, maxVisited, out);
    }

    public StructureReport scanConnectedStructure(WDCRegionSnapshot region, int x, int y, int z, BlockMatcher members, int connectivity, int maxVisited, StructureReport out) {
        return SpatialOps.structure(ScanSupport.snapshot(region), x, y, z, members, connectivity, maxVisited, out);
    }

    public WDCVisitResult matchTemplate(Level level, WDCTemplate template, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int maxMatches, TemplateVisitor visitor) {
        return SpatialOps.template(ScanSupport.live(level, SpatialOps.OPERATION), template, minX, minY, minZ, maxX, maxY, maxZ, false, false, maxMatches, visitor);
    }

    public WDCVisitResult matchTemplate(WDCRegionSnapshot region, WDCTemplate template, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int maxMatches, TemplateVisitor visitor) {
        return SpatialOps.template(ScanSupport.snapshot(region), template, minX, minY, minZ, maxX, maxY, maxZ, false, false, maxMatches, visitor);
    }

    public WDCVisitResult matchPatternRotated(Level level, WDCTemplate template, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, boolean includeMirrored, int maxMatches, TemplateVisitor visitor) {
        return SpatialOps.template(ScanSupport.live(level, SpatialOps.OPERATION), template, minX, minY, minZ, maxX, maxY, maxZ, true, includeMirrored, maxMatches, visitor);
    }

    public WDCVisitResult matchPatternRotated(WDCRegionSnapshot region, WDCTemplate template, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, boolean includeMirrored, int maxMatches, TemplateVisitor visitor) {
        return SpatialOps.template(ScanSupport.snapshot(region), template, minX, minY, minZ, maxX, maxY, maxZ, true, includeMirrored, maxMatches, visitor);
    }

    public AuraResult weightedAuraScore(Level level, int centerX, int centerY, int centerZ, int radius, AuraRules rules, AuraResult out) {
        return SpatialOps.aura(ScanSupport.live(level, SpatialOps.OPERATION), centerX, centerY, centerZ, radius, rules, out);
    }

    public AuraResult weightedAuraScore(WDCRegionSnapshot region, int centerX, int centerY, int centerZ, int radius, AuraRules rules, AuraResult out) {
        return SpatialOps.aura(ScanSupport.snapshot(region), centerX, centerY, centerZ, radius, rules, out);
    }

    public SymmetryResult checkSymmetry(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, SymmetryMode mode, boolean ignoreAirVariants, SymmetryResult out) {
        return SpatialOps.symmetry(ScanSupport.live(level, SpatialOps.OPERATION), minX, minY, minZ, maxX, maxY, maxZ, mode, ignoreAirVariants, out);
    }

    public SymmetryResult checkSymmetry(WDCRegionSnapshot region, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, SymmetryMode mode, boolean ignoreAirVariants, SymmetryResult out) {
        return SpatialOps.symmetry(ScanSupport.snapshot(region), minX, minY, minZ, maxX, maxY, maxZ, mode, ignoreAirVariants, out);
    }

    public WDCVisitResult visitBoxShell(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int thickness, BlockMatcher filter, StateVisitor visitor) {
        return SpatialOps.shell(ScanSupport.live(level, SpatialOps.OPERATION), minX, minY, minZ, maxX, maxY, maxZ, thickness, filter, visitor);
    }

    public WDCVisitResult visitBoxShell(WDCRegionSnapshot region, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int thickness, BlockMatcher filter, StateVisitor visitor) {
        return SpatialOps.shell(ScanSupport.snapshot(region), minX, minY, minZ, maxX, maxY, maxZ, thickness, filter, visitor);
    }

    public CuboidReport validateCuboid(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int thickness, BlockMatcher shell, BlockMatcher corner, BlockMatcher interior, CuboidReport out) {
        return SpatialOps.cuboid(ScanSupport.live(level, SpatialOps.OPERATION), minX, minY, minZ, maxX, maxY, maxZ, thickness, shell, corner, interior, out);
    }

    public CuboidReport validateCuboid(WDCRegionSnapshot region, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int thickness, BlockMatcher shell, BlockMatcher corner, BlockMatcher interior, CuboidReport out) {
        return SpatialOps.cuboid(ScanSupport.snapshot(region), minX, minY, minZ, maxX, maxY, maxZ, thickness, shell, corner, interior, out);
    }

    public ImmovableReport auditRegionImmovables(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, ImmovableReport out) {
        return SpatialOps.immovables(ScanSupport.live(level, SpatialOps.OPERATION), minX, minY, minZ, maxX, maxY, maxZ, out);
    }

    public ImmovableReport auditRegionImmovables(WDCRegionSnapshot region, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, ImmovableReport out) {
        return SpatialOps.immovables(ScanSupport.snapshot(region), minX, minY, minZ, maxX, maxY, maxZ, out);
    }

    public SpawnCandidates findSpawnCandidates(Level level, int centerX, int centerY, int centerZ, int radius, SpawnOptions options, int maxResults, SpawnCandidates out) {
        return SpatialOps.spawn(ScanSupport.live(level, SpatialOps.OPERATION), centerX, centerY, centerZ, radius, options, maxResults, out);
    }

    public SpawnCandidates findSpawnCandidates(WDCRegionSnapshot region, int centerX, int centerY, int centerZ, int radius, SpawnOptions options, int maxResults, SpawnCandidates out) {
        return SpatialOps.spawn(ScanSupport.snapshot(region), centerX, centerY, centerZ, radius, options, maxResults, out);
    }

    public int checkLineOfSightBatch(Level level, double originX, double originY, double originZ, double[] targets, int count, BlockMatcher blockers, double maxDistance, byte[] out) {
        return SpatialOps.lineOfSight(ScanSupport.live(level, SpatialOps.OPERATION), originX, originY, originZ, targets, count, blockers, maxDistance, out);
    }

    public int checkLineOfSightBatch(WDCRegionSnapshot region, double originX, double originY, double originZ, double[] targets, int count, BlockMatcher blockers, double maxDistance, byte[] out) {
        return SpatialOps.lineOfSight(ScanSupport.snapshot(region), originX, originY, originZ, targets, count, blockers, maxDistance, out);
    }

    public WorkTargets findWorkTargetsIfChanged(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockMatcher targets,
                                                long[] lastVersions, int maxResults, WorkTargets out) {
        VoxelSource source = ScanSupport.live(level, SpatialOps.OPERATION);
        SpatialOps.enter(MonitorApi.FIND_WORK_TARGETS_IF_CHANGED, WDCApiMonitor.posKey(minX, minY, minZ));
        ScanSupport.checkBox(minX, minY, minZ, maxX, maxY, maxZ);
        if (targets == null || lastVersions == null) throw new IllegalArgumentException("targets and lastVersions must not be null");
        int cap = SpatialOps.matchCap(maxResults);
        long sections = (long) ((maxX >> 4) - (minX >> 4) + 1) * ((maxZ >> 4) - (minZ >> 4) + 1) * ((maxY >> 4) - (minY >> 4) + 1);
        if (lastVersions.length < sections) {
            throw new IllegalArgumentException("lastVersions must hold at least " + sections + " entries but has " + lastVersions.length);
        }
        WorkTargets result = out == null ? new WorkTargets() : out;
        result.reset();
        result.sectionsChecked = (int) sections;
        result.sectionsChanged = net.wdc.core.world.live.LiveVersions.refreshSections(level, minX, minY, minZ, maxX, maxY, maxZ, lastVersions, null);
        if (result.sectionsChanged == 0) return result;
        result.changed = true;
        net.wdc.core.api.spatial.ScanStep step = new net.wdc.core.api.spatial.ScanStep();
        net.wdc.core.world.voxel.Builders.scanFrom(source, minX, minY, minZ, maxX, maxY, maxZ, ScanSupport.test(targets), 0L, Long.MAX_VALUE, cap,
                (x, y, z, id) -> {
                    result.add(x, y, z);
                    return true;
                }, step);
        result.capped = step.matches >= cap && !step.exhausted;
        result.unloadedCells = (int) Math.min(Integer.MAX_VALUE, step.unloadedCells);
        if (result.capped) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
        return result;
    }

    public WorkstationHits findWorkstationsInRadius(Level level, int centerX, int centerY, int centerZ, int radius, WorkstationHits out) {
        return findWorkstationsInRadius(level, centerX, centerY, centerZ, radius, null, out);
    }

    public WorkstationHits findWorkstationsInRadius(Level level, int centerX, int centerY, int centerZ, int radius, String professionId, WorkstationHits out) {
        ScanSupport.live(level, SpatialOps.OPERATION);
        SpatialOps.enter(MonitorApi.FIND_WORKSTATIONS_IN_RADIUS, WDCApiMonitor.posKey(centerX, centerY, centerZ));
        ScanSupport.checkRadius(radius, "radius");
        WorkstationHits target = out == null ? new WorkstationHits() : out;
        target.reset();
        int limit = SpatialOps.visitedCap(0);
        net.wdc.core.world.live.WorkstationSearch.run(level, centerX, centerY, centerZ, radius, professionId, limit, target);
        if (target.capped) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
        return target;
    }

    private static WDCCoverage coverage(VoxelSource source, int minX, int minZ, int maxX, int maxZ) {
        int chunks = 0;
        int live = 0;
        for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
            for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
                chunks++;
                if (source.isLoaded(cx << 4, cz << 4)) live++;
            }
        }
        return new WDCCoverage(chunks, live, chunks - live);
    }
}

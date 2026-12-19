package net.wdc.core.api.spatial;

import net.wdc.core.api.request.BlockMatcher;
import net.wdc.core.config.ScanLimits;
import net.wdc.core.config.WDCConfig;
import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.debug.WDCOps;
import net.wdc.core.debug.monitor.MonitorApi;
import net.wdc.core.debug.monitor.WDCApiMonitor;
import net.wdc.core.world.live.ScanSupport;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;
import net.wdc.core.world.voxel.Builders;
import net.wdc.core.world.voxel.Composition;
import net.wdc.core.world.voxel.Flood;
import net.wdc.core.world.voxel.PaletteVoxels;
import net.wdc.core.world.voxel.Patterns;
import net.wdc.core.world.voxel.RayMarcher;
import net.wdc.core.world.voxel.StateTest;
import net.wdc.core.world.voxel.Standing;
import net.wdc.core.world.voxel.VoxelSource;

import java.util.ArrayList;
import java.util.List;

final class SpatialOps {

    static final String OPERATION = "spatial scans (pass a WDCRegionSnapshot to run them from other threads)";
    private static final int MAX_SPAWN_RESULTS = 4096;

    private SpatialOps() {}

    static void enter(MonitorApi api, long key) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.SCAN_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(api, key);
    }

    static int visitedCap(int requested) {
        int cap = ScanLimits.floodVisited(WDCConfig.get().defaultFloodFillMaxVisited);
        if (requested < 1) return cap;
        if (requested > cap) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
            return cap;
        }
        return requested;
    }

    static int matchCap(int requested) {
        if (requested < 1) throw new IllegalArgumentException("maxMatches must be at least 1 but was " + requested);
        return visitedCap(requested);
    }

    static WDCCoverage coverage(VoxelSource source, int minX, int minZ, int maxX, int maxZ) {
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

    static DiffSummary diff(VoxelSource a, VoxelSource b, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, boolean ignoreAirVariants, DiffVisitor visitor) {
        enter(MonitorApi.DIFF, WDCApiMonitor.posKey(minX, minY, minZ));
        ScanSupport.checkBox(minX, minY, minZ, maxX, maxY, maxZ);
        StateTest air = ignoreAirVariants ? ScanSupport.rules().airLike : null;
        return Builders.diff(a, b, minX, minY, minZ, maxX, maxY, maxZ, air, visitor);
    }

    static DiffSummary diffPalette(VoxelSource source, WDCRegionPalette pattern, boolean ignoreAirVariants, DiffVisitor visitor) {
        if (pattern == null) throw new IllegalArgumentException("pattern must not be null");
        VoxelSource view = new PaletteVoxels(pattern, source.airStateId());
        return diff(source, view, pattern.originX(), pattern.originY(), pattern.originZ(), pattern.originX() + pattern.sizeX() - 1,
                pattern.originY() + pattern.sizeY() - 1, pattern.originZ() + pattern.sizeZ() - 1, ignoreAirVariants, visitor);
    }

    static WDCMaterialTally tally(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, boolean includeAir, WDCMaterialTally out) {
        enter(MonitorApi.TALLY_MATERIALS, WDCApiMonitor.posKey(minX, minY, minZ));
        ScanSupport.checkBox(minX, minY, minZ, maxX, maxY, maxZ);
        WDCMaterialTally target = out == null ? new WDCMaterialTally() : out;
        WDCComposition composition = new WDCComposition();
        Composition.tally(source, minX, minY, minZ, maxX, maxY, maxZ, composition);
        WDCMaterialTally.fill(composition, ScanSupport.rules().registry, includeAir, target);
        return target;
    }

    static NextMatch findNext(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockMatcher matcher, long fromIndex, NextMatch out) {
        enter(MonitorApi.FIND_NEXT_MATCHING, WDCApiMonitor.posKey(minX, minY, minZ));
        ScanSupport.checkBox(minX, minY, minZ, maxX, maxY, maxZ);
        NextMatch target = out == null ? new NextMatch() : out;
        target.reset();
        ScanStep step = new ScanStep();
        int[] hit = new int[4];
        Builders.scanFrom(source, minX, minY, minZ, maxX, maxY, maxZ, ScanSupport.test(matcher), fromIndex, Long.MAX_VALUE, 1, (x, y, z, id) -> {
            hit[0] = x;
            hit[1] = y;
            hit[2] = z;
            hit[3] = id;
            return true;
        }, step);
        target.found = step.matches > 0;
        target.exhausted = step.exhausted;
        if (target.found) {
            target.x = hit[0];
            target.y = hit[1];
            target.z = hit[2];
            target.stateId = hit[3];
        }
        target.nextIndex = step.next;
        target.reads = step.reads;
        target.unloadedCells = step.unloadedCells;
        return target;
    }

    static ScanCursor cursor(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockMatcher matcher) {
        enter(MonitorApi.RESUMABLE_CURSOR, WDCApiMonitor.posKey(minX, minY, minZ));
        ScanSupport.checkBox(minX, minY, minZ, maxX, maxY, maxZ);
        return ScanCursor.over(minX, minY, minZ, maxX, maxY, maxZ, matcher);
    }

    static ScanStep advance(VoxelSource source, ScanCursor cursor, long maxReads, int maxMatches, StateVisitor visitor, ScanStep out) {
        enter(MonitorApi.ADVANCE_CURSOR, WDCApiMonitor.posKey(cursor.minX(), cursor.minY(), cursor.minZ()));
        if (maxReads < 1L) throw new IllegalArgumentException("maxReads must be at least 1 but was " + maxReads);
        if (maxMatches < 1) throw new IllegalArgumentException("maxMatches must be at least 1 but was " + maxMatches);
        ScanStep step = out == null ? new ScanStep() : out;
        Builders.scanFrom(source, cursor.minX(), cursor.minY(), cursor.minZ(), cursor.maxX(), cursor.maxY(), cursor.maxZ(), ScanSupport.test(cursor.matcher()),
                cursor.position(), maxReads, maxMatches, visitor, step);
        cursor.record(step);
        return step;
    }

    static WDCVisitResult shape(VoxelSource source, ScanShape shape, BlockMatcher matcher, StateVisitor visitor) {
        if (shape == null) throw new IllegalArgumentException("shape must not be null");
        enter(MonitorApi.SCAN_SHAPE, WDCApiMonitor.posKey(shape.minX(), shape.minY(), shape.minZ()));
        ScanSupport.checkBox(shape.minX(), shape.minY(), shape.minZ(), shape.maxX(), shape.maxY(), shape.maxZ());
        ScanStep step = new ScanStep();
        Builders.scanShape(source, shape, ScanSupport.test(matcher), visitor, step);
        return new WDCVisitResult(step.matches, step.stopped, coverage(source, shape.minX(), shape.minZ(), shape.maxX(), shape.maxZ()));
    }

    static WDCRegionPalette capture(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        enter(MonitorApi.CAPTURE_REGION_PALETTE, WDCApiMonitor.posKey(minX, minY, minZ));
        ScanSupport.checkBox(minX, minY, minZ, maxX, maxY, maxZ);
        long volume = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        int cap = ScanLimits.captureVolume(WDCConfig.get().maxCaptureVolumeBlocks);
        if (volume > cap) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
            throw new IllegalArgumentException("the region holds " + volume + " blocks but at most " + cap + " may be captured (maxCaptureVolumeBlocks)");
        }
        return Builders.capture(source, minX, minY, minZ, maxX, maxY, maxZ);
    }

    static FloodResult flood(VoxelSource source, int x, int y, int z, BlockMatcher pass, int connectivity, int maxVisited, FloodVisitor visitor, FloodResult out, MonitorApi api) {
        enter(api, WDCApiMonitor.posKey(x, y, z));
        FloodResult target = out == null ? FloodResult.collecting() : out;
        Flood.fill(source, x, y, z, ScanSupport.test(pass), connectivity, visitedCap(maxVisited), visitor, target);
        if (target.capped) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
        return target;
    }

    static FloodResult drain(VoxelSource source, int x, int y, int z, boolean sourcesOnly, int maxVisited, FloodResult out) {
        enter(MonitorApi.FIND_FLUID_DRAIN_ORDER, WDCApiMonitor.posKey(x, y, z));
        if (out != null && !out.isCollecting()) throw new IllegalArgumentException("out must be created with FloodResult.collecting()");
        FloodResult target = out == null ? FloodResult.collecting() : out;
        ScanSupport.Rules rules = ScanSupport.rules();
        int startId = y < source.minY() || y >= source.maxY() ? VoxelSource.NULL_STATE : source.stateIdAt(x, y, z);
        int kind = startId == VoxelSource.NULL_STATE ? 0 : rules.fluidKind.applyAsInt(startId);
        if (kind == 0) {
            target.reset();
            target.startRejected = true;
            target.touchedUnloaded = !source.isLoaded(x, z);
            return target;
        }
        GlobalBlockStateRegistry registry = rules.registry;
        StateTest sourceTest = sourcesOnly ? id -> id >= 0 && id < registry.size() && registry.fluidInfoOf(id).source() : null;
        Flood.drainOrder(source, x, y, z, id -> rules.fluidKind.applyAsInt(id) == kind, sourceTest, Math.min(visitedCap(maxVisited), 1 << 20), target);
        if (target.capped) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
        return target;
    }

    static StructureReport structure(VoxelSource source, int x, int y, int z, BlockMatcher members, int connectivity, int maxVisited, StructureReport out) {
        enter(MonitorApi.SCAN_CONNECTED_STRUCTURE, WDCApiMonitor.posKey(x, y, z));
        StructureReport target = out == null ? new StructureReport() : out;
        ScanSupport.Rules rules = ScanSupport.rules();
        StateTest test = members != null ? ScanSupport.test(members) : id -> id >= 0 && !rules.airLike.test(id) && !rules.fluid.test(id);
        Flood.structure(source, x, y, z, test, connectivity, visitedCap(maxVisited), target);
        if (target.capped) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
        return target;
    }

    private static StateTest[] cellsOf(WDCTemplate template) {
        StateTest[] cells = new StateTest[(int) template.volume()];
        int i = 0;
        for (int y = 0; y < template.sizeY(); y++) {
            for (int z = 0; z < template.sizeZ(); z++) {
                for (int x = 0; x < template.sizeX(); x++) {
                    BlockMatcher matcher = template.matcherAt(x, y, z);
                    cells[i++] = matcher == null ? null : ScanSupport.test(matcher);
                }
            }
        }
        return cells;
    }

    static WDCVisitResult template(VoxelSource source, WDCTemplate template, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, boolean rotations, boolean mirrored,
                                   int maxMatches, TemplateVisitor visitor) {
        if (template == null) throw new IllegalArgumentException("template must not be null");
        enter(rotations ? MonitorApi.MATCH_PATTERN_ROTATED : MonitorApi.MATCH_TEMPLATE, WDCApiMonitor.posKey(minX, minY, minZ));
        ScanSupport.checkBox(minX, minY, minZ, maxX, maxY, maxZ);
        int limit = matchCap(maxMatches);
        List<WDCTemplate> variants = new ArrayList<>();
        List<Integer> orientations = new ArrayList<>();
        int mirrors = rotations && mirrored ? 2 : 1;
        int turns = rotations ? 4 : 1;
        for (int m = 0; m < mirrors; m++) {
            WDCTemplate base = m == 1 ? template.mirroredX() : template;
            for (int t = 0; t < turns; t++) {
                WDCTemplate variant = base.rotatedY(t);
                boolean duplicate = false;
                for (WDCTemplate seen : variants) if (seen.sameShapeAs(variant)) duplicate = true;
                if (duplicate) continue;
                variants.add(variant);
                orientations.add(t | (m << 2));
            }
        }
        ScanStep step = new ScanStep();
        for (int i = 0; i < variants.size() && !step.stopped && step.matches < limit; i++) {
            WDCTemplate variant = variants.get(i);
            Patterns.matchTemplate(source, variant.sizeX(), variant.sizeY(), variant.sizeZ(), cellsOf(variant), minX, minY, minZ, maxX, maxY, maxZ,
                    orientations.get(i), limit, visitor, step);
            if (step.budgetReached) break;
        }
        if (step.matches >= limit) WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
        return new WDCVisitResult(step.matches, step.stopped, coverage(source, minX, minZ, maxX + template.sizeX(), maxZ + template.sizeZ()));
    }

    static AuraResult aura(VoxelSource source, int cx, int cy, int cz, int radius, AuraRules rules, AuraResult out) {
        if (rules == null) throw new IllegalArgumentException("rules must not be null");
        enter(MonitorApi.WEIGHTED_AURA_SCORE, WDCApiMonitor.posKey(cx, cy, cz));
        ScanSupport.checkRadius(radius, "radius");
        AuraResult target = out == null ? new AuraResult() : out;
        StateTest[] tests = new StateTest[rules.size()];
        double[] weights = new double[rules.size()];
        for (int i = 0; i < tests.length; i++) {
            tests[i] = ScanSupport.test(rules.matcher(i));
            weights[i] = rules.weight(i);
        }
        Patterns.aura(source, cx, cy, cz, radius, tests, weights, rules.falloff(), ScanSupport.test(rules.union()), target);
        return target;
    }

    static SymmetryResult symmetry(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, SymmetryMode mode, boolean ignoreAirVariants, SymmetryResult out) {
        enter(MonitorApi.CHECK_SYMMETRY, WDCApiMonitor.posKey(minX, minY, minZ));
        ScanSupport.checkBox(minX, minY, minZ, maxX, maxY, maxZ);
        SymmetryResult target = out == null ? new SymmetryResult() : out;
        Patterns.symmetry(source, minX, minY, minZ, maxX, maxY, maxZ, mode, ignoreAirVariants ? ScanSupport.rules().airLike : null, target);
        return target;
    }

    static WDCVisitResult shell(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int thickness, BlockMatcher filter, StateVisitor visitor) {
        enter(MonitorApi.VISIT_BOX_SHELL, WDCApiMonitor.posKey(minX, minY, minZ));
        ScanSupport.checkBox(minX, minY, minZ, maxX, maxY, maxZ);
        ScanStep step = new ScanStep();
        Patterns.shell(source, minX, minY, minZ, maxX, maxY, maxZ, thickness, filter == null ? null : ScanSupport.test(filter), visitor, step);
        return new WDCVisitResult(step.matches, step.stopped, coverage(source, minX, minZ, maxX, maxZ));
    }

    static CuboidReport cuboid(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int thickness, BlockMatcher shell, BlockMatcher corner,
                               BlockMatcher interior, CuboidReport out) {
        if (shell == null) throw new IllegalArgumentException("shell must not be null");
        enter(MonitorApi.VALIDATE_CUBOID, WDCApiMonitor.posKey(minX, minY, minZ));
        ScanSupport.checkBox(minX, minY, minZ, maxX, maxY, maxZ);
        CuboidReport target = out == null ? new CuboidReport() : out;
        Patterns.cuboid(source, minX, minY, minZ, maxX, maxY, maxZ, thickness, ScanSupport.test(shell), corner == null ? null : ScanSupport.test(corner),
                interior == null ? null : ScanSupport.test(interior), target);
        return target;
    }

    static ImmovableReport immovables(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, ImmovableReport out) {
        enter(MonitorApi.AUDIT_REGION_IMMOVABLES, WDCApiMonitor.posKey(minX, minY, minZ));
        ScanSupport.checkBox(minX, minY, minZ, maxX, maxY, maxZ);
        ImmovableReport target = out == null ? new ImmovableReport() : out;
        ScanSupport.Rules rules = ScanSupport.rules();
        Patterns.immovables(source, minX, minY, minZ, maxX, maxY, maxZ, rules.immovableMask, rules.airLike, target);
        return target;
    }

    static SpawnCandidates spawn(VoxelSource source, int cx, int cy, int cz, int radius, SpawnOptions options, int maxResults, SpawnCandidates out) {
        enter(MonitorApi.FIND_SPAWN_CANDIDATES, WDCApiMonitor.posKey(cx, cy, cz));
        ScanSupport.checkRadius(radius, "radius");
        if (maxResults < 1) throw new IllegalArgumentException("maxResults must be at least 1 but was " + maxResults);
        int limit = maxResults;
        if (limit > MAX_SPAWN_RESULTS) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
            limit = MAX_SPAWN_RESULTS;
        }
        SpawnOptions o = options == null ? SpawnOptions.defaults() : options;
        SpawnCandidates target = out == null ? new SpawnCandidates() : out;
        ScanSupport.Rules rules = ScanSupport.rules();
        StateTest floor = rules.standFloor;
        if (o.requiredFloor != null) {
            StateTest required = ScanSupport.test(o.requiredFloor);
            StateTest base = floor;
            floor = id -> base.test(id) && required.test(id);
        }
        floor = ScanSupport.orNot(floor, o.forbiddenFloor, true);
        floor = ScanSupport.orNot(floor, o.extraHazards, true);
        StateTest body = ScanSupport.orNot(rules.standBody, o.extraHazards, true);
        Standing.spawnCandidates(source, cx, cy, cz, radius, o.minY, o.maxY, o.headroom, floor, body, o.maxBlockLight, o.maxSkyLight, limit, target);
        return target;
    }

    static int lineOfSight(VoxelSource source, double ox, double oy, double oz, double[] targets, int count, BlockMatcher blockers, double maxDistance, byte[] out) {
        enter(MonitorApi.CHECK_LINE_OF_SIGHT_BATCH, WDCApiMonitor.posKey((int) Math.floor(ox), (int) Math.floor(oy), (int) Math.floor(oz)));
        if (count < 0) throw new IllegalArgumentException("count must not be negative but was " + count);
        int cap = ScanLimits.losTargets(WDCConfig.get().maxLosBatchTargets);
        int processed = count;
        if (processed > cap) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
            processed = cap;
        }
        if (Double.isNaN(maxDistance) || maxDistance < 0.0) throw new IllegalArgumentException("maxDistance must not be negative or NaN");
        double distanceCap = ScanLimits.rayDistance(WDCConfig.get().maxRaycastDistance);
        double effective = Math.min(maxDistance, distanceCap);
        StateTest test = blockers == null ? ScanSupport.rules().solid : ScanSupport.test(blockers);
        return Standing.lineOfSight(source, new RayMarcher(), ox, oy, oz, targets, processed, test, effective, out);
    }
}

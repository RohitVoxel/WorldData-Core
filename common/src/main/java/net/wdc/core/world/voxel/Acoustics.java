package net.wdc.core.world.voxel;

import net.wdc.core.api.acoustics.MaterialWeights;
import net.wdc.core.api.acoustics.OcclusionResult;
import net.wdc.core.api.acoustics.RoomProbeResult;

import java.util.function.IntUnaryOperator;

public final class Acoustics {

    private static final double GOLDEN_ANGLE = Math.PI * (3.0 - Math.sqrt(5.0));

    private Acoustics() {}

    private static final class FirstBarrier implements RayMarcher.Sink {
        final StateTest barrier;
        final IntUnaryOperator classOf;
        double distance;
        int materialClass;

        FirstBarrier(StateTest barrier, IntUnaryOperator classOf) {
            this.barrier = barrier;
            this.classOf = classOf;
        }

        @Override
        public boolean visit(int x, int y, int z, int stateId, int face, double tEnter, double tExit) {
            if (!barrier.test(stateId)) return false;
            distance = tEnter;
            materialClass = classOf.applyAsInt(stateId);
            return true;
        }
    }

    private static final class Overlay implements StateTest, IntUnaryOperator {
        final StateTest base;
        final IntUnaryOperator classOf;
        final OverrideTable table;

        Overlay(StateTest base, IntUnaryOperator classOf, OverrideTable table) {
            this.base = base;
            this.classOf = classOf;
            this.table = table;
        }

        @Override
        public boolean test(int stateId) {
            return base.test(stateId) && table.bucketOf(stateId) != OverrideTable.NONE;
        }

        @Override
        public int applyAsInt(int stateId) {
            int bucket = table.bucketOf(stateId);
            return bucket == OverrideTable.NO_OVERRIDE || bucket == OverrideTable.NONE ? classOf.applyAsInt(stateId) : bucket;
        }
    }

    public static void probeRoom(VoxelSource source, RayMarcher marcher, double x, double y, double z, int rayCount, int maxRayCount,
                                 double maxDistance, StateTest barrier, IntUnaryOperator classOf, RoomProbeResult out) {
        probeRoom(source, marcher, x, y, z, rayCount, maxRayCount, maxDistance, barrier, classOf, null, out);
    }

    public static void probeRoom(VoxelSource source, RayMarcher marcher, double x, double y, double z, int rayCount, int maxRayCount,
                                 double maxDistance, StateTest barrier, IntUnaryOperator classOf, OverrideTable overrides, RoomProbeResult out) {
        if (source == null || barrier == null || classOf == null || out == null) throw new IllegalArgumentException("source, barrier, classOf and out must not be null");
        if (rayCount < 1) throw new IllegalArgumentException("rayCount must be at least 1 but was " + rayCount);
        if (maxRayCount < 1) throw new IllegalArgumentException("maxRayCount must be at least 1 but was " + maxRayCount);
        RayMarcher.requireWorldCoordinate(x, "x");
        RayMarcher.requireWorldCoordinate(y, "y");
        RayMarcher.requireWorldCoordinate(z, "z");
        RayMarcher.requireFinite(maxDistance, "maxDistance");
        if (maxDistance <= 0.0) throw new IllegalArgumentException("maxDistance must be positive but was " + maxDistance);
        if (overrides != null && !overrides.isEmpty()) {
            Overlay overlay = new Overlay(barrier, classOf, overrides);
            barrier = overlay;
            classOf = overlay;
        }
        out.reset();
        int fired = Math.min(rayCount, maxRayCount);
        out.raysRequested = rayCount;
        out.raysFired = fired;
        out.rayCountClamped = fired < rayCount;
        out.maxDistance = maxDistance;
        FirstBarrier sink = new FirstBarrier(barrier, classOf);
        int hits = 0;
        int unloaded = 0;
        int upRays = 0;
        int skyRays = 0;
        double hitSum = 0.0;
        double min = Double.MAX_VALUE;
        double max = 0.0;
        int voxels = 0;
        for (int i = 0; i < fired; i++) {
            double dy = 1.0 - 2.0 * (i + 0.5) / fired;
            double radius = Math.sqrt(Math.max(0.0, 1.0 - dy * dy));
            double angle = i * GOLDEN_ANGLE;
            double dx = radius * Math.cos(angle);
            double dz = radius * Math.sin(angle);
            sink.distance = 0.0;
            int result = marcher.march(source, x, y, z, dx, dy, dz, maxDistance, sink);
            voxels += marcher.voxels();
            if (dy > 0.0) upRays++;
            if (result == RayMarcher.STOPPED) {
                hits++;
                hitSum += sink.distance;
                min = Math.min(min, sink.distance);
                max = Math.max(max, sink.distance);
                out.materialHits[sink.materialClass < 0 || sink.materialClass >= MaterialWeights.CLASSES ? MaterialWeights.STONE : sink.materialClass]++;
            } else if (result == RayMarcher.UNLOADED) {
                unloaded++;
            } else if (dy > 0.0) {
                skyRays++;
            }
        }
        out.hits = hits;
        out.voxels = voxels;
        out.enclosureRatio = hits / (double) fired;
        out.averageWallDistance = hits == 0 ? 0.0 : hitSum / hits;
        out.averageRayDistance = (hitSum + (fired - hits) * maxDistance) / fired;
        out.minWallDistance = hits == 0 ? 0.0 : min;
        out.maxWallDistance = hits == 0 ? 0.0 : max;
        out.openSkyRatio = upRays == 0 ? 0.0 : skyRays / (double) upRays;
        out.unloadedRatio = unloaded / (double) fired;
    }

    private static final class Occlusion implements RayMarcher.Sink {
        final StateTest occluder;
        final IntUnaryOperator classOf;
        final MaterialWeights weights;
        final OcclusionResult out;
        final double limit;

        Occlusion(StateTest occluder, IntUnaryOperator classOf, MaterialWeights weights, OcclusionResult out, double limit) {
            this.occluder = occluder;
            this.classOf = classOf;
            this.weights = weights;
            this.out = out;
            this.limit = limit;
        }

        @Override
        public boolean visit(int x, int y, int z, int stateId, int face, double tEnter, double tExit) {
            if (!occluder.test(stateId)) return false;
            double length = Math.min(tExit, limit) - Math.max(tEnter, 0.0);
            if (length <= 0.0) return false;
            int materialClass = classOf.applyAsInt(stateId);
            if (materialClass < 0 || materialClass >= MaterialWeights.CLASSES) materialClass = MaterialWeights.STONE;
            out.thickness += length;
            out.dampening += length * weights.weight(materialClass);
            out.materialThickness[materialClass] += length;
            out.occluders++;
            out.blocked = true;
            return false;
        }
    }

    public static void traceOcclusion(VoxelSource source, RayMarcher marcher, double sx, double sy, double sz, double lx, double ly, double lz,
                                      double maxLength, StateTest occluder, IntUnaryOperator classOf, MaterialWeights weights, OcclusionResult out) {
        traceOcclusion(source, marcher, sx, sy, sz, lx, ly, lz, maxLength, occluder, classOf, weights, null, out);
    }

    public static void traceOcclusion(VoxelSource source, RayMarcher marcher, double sx, double sy, double sz, double lx, double ly, double lz,
                                      double maxLength, StateTest occluder, IntUnaryOperator classOf, MaterialWeights weights, OverrideTable overrides,
                                      OcclusionResult out) {
        if (source == null || occluder == null || classOf == null || weights == null || out == null) throw new IllegalArgumentException("arguments must not be null");
        RayMarcher.requireWorldCoordinate(sx, "source x");
        RayMarcher.requireWorldCoordinate(sy, "source y");
        RayMarcher.requireWorldCoordinate(sz, "source z");
        RayMarcher.requireWorldCoordinate(lx, "listener x");
        RayMarcher.requireWorldCoordinate(ly, "listener y");
        RayMarcher.requireWorldCoordinate(lz, "listener z");
        RayMarcher.requireFinite(maxLength, "maxLength");
        if (maxLength <= 0.0) throw new IllegalArgumentException("maxLength must be positive but was " + maxLength);
        if (overrides != null && !overrides.isEmpty()) {
            Overlay overlay = new Overlay(occluder, classOf, overrides);
            occluder = overlay;
            classOf = overlay;
        }
        out.reset();
        double dx = lx - sx;
        double dy = ly - sy;
        double dz = lz - sz;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        out.distance = length;
        if (length < 1.0E-9) return;
        double limit = Math.min(length, maxLength);
        out.capped = limit < length;
        Occlusion sink = new Occlusion(occluder, classOf, weights, out, limit);
        int result = marcher.march(source, sx, sy, sz, dx, dy, dz, limit, sink);
        out.voxels = marcher.voxels();
        if (result == RayMarcher.UNLOADED || result == RayMarcher.OUT_OF_WORLD) out.complete = false;
        if (out.capped) out.complete = false;
    }
}

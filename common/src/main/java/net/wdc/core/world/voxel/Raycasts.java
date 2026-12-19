package net.wdc.core.world.voxel;

import net.wdc.core.api.spatial.PiercingHitBuffer;
import net.wdc.core.api.spatial.RaycastResult;
import net.wdc.core.api.spatial.RaycastStatus;

public final class Raycasts {

    private Raycasts() {}

    private static RaycastStatus statusOf(int marched) {
        return switch (marched) {
            case RayMarcher.STOPPED -> RaycastStatus.HIT;
            case RayMarcher.UNLOADED -> RaycastStatus.UNLOADED;
            case RayMarcher.OUT_OF_WORLD -> RaycastStatus.OUT_OF_WORLD;
            default -> RaycastStatus.MISS;
        };
    }

    private static final class FirstHit implements RayMarcher.Sink {
        final StateTest stopOn;
        final RaycastResult out;
        final double ox;
        final double oy;
        final double oz;
        final double dx;
        final double dy;
        final double dz;

        FirstHit(StateTest stopOn, RaycastResult out, double ox, double oy, double oz, double dx, double dy, double dz) {
            this.stopOn = stopOn;
            this.out = out;
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
        }

        @Override
        public boolean visit(int x, int y, int z, int stateId, int face, double tEnter, double tExit) {
            if (!stopOn.test(stateId)) return false;
            out.x = x;
            out.y = y;
            out.z = z;
            out.stateId = stateId;
            out.face = face;
            out.distance = tEnter;
            out.hitX = ox + dx * tEnter;
            out.hitY = oy + dy * tEnter;
            out.hitZ = oz + dz * tEnter;
            return true;
        }
    }

    public static double[] unit(double dx, double dy, double dz) {
        double scale = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
        if (scale == 0.0 || Double.isNaN(scale) || Double.isInfinite(scale)) throw new IllegalArgumentException("direction must be finite and not the zero vector");
        double nx = dx / scale;
        double ny = dy / scale;
        double nz = dz / scale;
        double length = Math.sqrt(nx * nx + ny * ny + nz * nz);
        return new double[]{nx / length, ny / length, nz / length};
    }

    public static boolean raycast(VoxelSource source, RayMarcher marcher, double ox, double oy, double oz, double dx, double dy, double dz,
                                  double maxDistance, StateTest stopOn, RaycastResult out) {
        if (source == null || stopOn == null || out == null) throw new IllegalArgumentException("source, stopOn and out must not be null");
        out.reset();
        double[] unit = unit(dx, dy, dz);
        FirstHit sink = new FirstHit(stopOn, out, ox, oy, oz, unit[0], unit[1], unit[2]);
        int marched = marcher.march(source, ox, oy, oz, dx, dy, dz, maxDistance, sink);
        out.status = statusOf(marched);
        out.voxels = marcher.voxels();
        if (marched != RayMarcher.STOPPED) {
            out.x = marcher.endX();
            out.y = marcher.endY();
            out.z = marcher.endZ();
            out.distance = Math.min(marcher.endDistance(), maxDistance);
        }
        return marched == RayMarcher.STOPPED;
    }

    private static final class Piercing implements RayMarcher.Sink {
        final StateTest stopOn;
        final StateTest record;
        final PiercingHitBuffer out;
        final int limit;
        boolean stoppedByBlock;

        Piercing(StateTest stopOn, StateTest record, PiercingHitBuffer out, int limit) {
            this.stopOn = stopOn;
            this.record = record;
            this.out = out;
            this.limit = limit;
        }

        @Override
        public boolean visit(int x, int y, int z, int stateId, int face, double tEnter, double tExit) {
            if (record.test(stateId)) {
                int slot = out.count++;
                out.positions[slot] = PosPack.pack(x, y, z);
                out.faces[slot] = face;
                out.stateIds[slot] = stateId;
                out.distances[slot] = tEnter;
            }
            if (stopOn.test(stateId)) {
                out.stopX = x;
                out.stopY = y;
                out.stopZ = z;
                out.stopFace = face;
                out.stopStateId = stateId;
                out.stopDistance = tEnter;
                stoppedByBlock = true;
                return true;
            }
            return out.count >= limit;
        }
    }

    public static int piercing(VoxelSource source, RayMarcher marcher, double ox, double oy, double oz, double dx, double dy, double dz,
                               double maxDistance, StateTest stopOn, StateTest record, int maxHits, PiercingHitBuffer out) {
        if (source == null || stopOn == null || record == null || out == null) throw new IllegalArgumentException("source, stopOn, record and out must not be null");
        if (maxHits < 1) throw new IllegalArgumentException("maxHits must be at least 1 but was " + maxHits);
        out.reset();
        int limit = Math.min(maxHits, out.capacity());
        Piercing sink = new Piercing(stopOn, record, out, limit);
        int marched = marcher.march(source, ox, oy, oz, dx, dy, dz, maxDistance, sink);
        out.voxels = marcher.voxels();
        if (marched == RayMarcher.STOPPED) {
            out.status = sink.stoppedByBlock ? RaycastStatus.HIT : RaycastStatus.LIMIT;
            out.capped = !sink.stoppedByBlock;
        } else {
            out.status = statusOf(marched);
        }
        return out.count;
    }
}

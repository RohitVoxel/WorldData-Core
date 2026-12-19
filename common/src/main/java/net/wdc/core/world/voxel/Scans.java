package net.wdc.core.world.voxel;

import net.wdc.core.api.spatial.BorderVisitor;
import net.wdc.core.api.spatial.SphereVisitor;

import java.util.Arrays;

public final class Scans {

    private static final int OFFSET_BITS = 10;
    private static final int OFFSET_BIAS = 1 << (OFFSET_BITS - 1);
    private static final int OFFSET_MASK = (1 << OFFSET_BITS) - 1;
    private static final int[] DX = {0, 0, 1, -1, 0, 0};
    private static final int[] DY = {0, 0, 0, 0, 1, -1};
    private static final int[] DZ = {-1, 1, 0, 0, 0, 0};

    private Scans() {}

    public static final class SphereStats {
        public int matches;
        public boolean stopped;
        public boolean limited;
    }

    private static int floorSqrt(int value) {
        int root = (int) Math.sqrt(value);
        while (root * root > value) root--;
        while ((root + 1) * (root + 1) <= value) root++;
        return root;
    }

    private static int ceilSqrt(int value) {
        int root = floorSqrt(value);
        return root * root == value ? root : root + 1;
    }

    private static long pack(int dx, int dy, int dz, int distanceSquared) {
        return ((long) distanceSquared << (OFFSET_BITS * 3))
                | ((long) (dx + OFFSET_BIAS) << (OFFSET_BITS * 2))
                | ((long) (dy + OFFSET_BIAS) << OFFSET_BITS)
                | (long) (dz + OFFSET_BIAS);
    }

    public static void sphereNearestFirst(VoxelSource source, int cx, int cy, int cz, int radius, StateTest test, int maxMatches,
                                          SphereVisitor visitor, SphereStats stats) {
        if (source == null || test == null || visitor == null || stats == null) throw new IllegalArgumentException("source, test, visitor and stats must not be null");
        if (radius < 0 || radius > OFFSET_BIAS - 1) throw new IllegalArgumentException("radius must be within 0.." + (OFFSET_BIAS - 1) + " but was " + radius);
        if (maxMatches < 1) throw new IllegalArgumentException("maxMatches must be at least 1 but was " + maxMatches);
        stats.matches = 0;
        stats.stopped = false;
        stats.limited = false;
        long[] band = new long[256];
        int minY = source.minY();
        int maxY = source.maxY();
        for (int shell = 0; shell <= radius; shell++) {
            int inner = shell == 0 ? -1 : (shell - 1) * (shell - 1);
            int outer = shell * shell;
            int count = 0;
            for (int dy = -shell; dy <= shell; dy++) {
                int y = cy + dy;
                if (y < minY || y >= maxY) continue;
                int dy2 = dy * dy;
                if (dy2 > outer) continue;
                for (int dz = -shell; dz <= shell; dz++) {
                    int rowSquared = dy2 + dz * dz;
                    if (rowSquared > outer) continue;
                    int z = cz + dz;
                    int high = outer - rowSquared;
                    int lowSquared = inner - rowSquared + 1;
                    int innerX = lowSquared <= 0 ? 0 : ceilSqrt(lowSquared);
                    int outerX = floorSqrt(high);
                    if (innerX > outerX) continue;
                    for (int side = 0; side < 2; side++) {
                        if (side == 1 && innerX == 0) break;
                        int from = side == 0 ? -outerX : innerX;
                        int to = side == 0 ? (innerX == 0 ? outerX : -innerX) : outerX;
                        int dx = from;
                        while (dx <= to) {
                            int x = cx + dx;
                            int chunkEnd = (x | 15) - cx;
                            int runEnd = Math.min(to, chunkEnd);
                            if (!source.mayContain(x, y, z, test)) {
                                dx = runEnd + 1;
                                continue;
                            }
                            for (int step = dx; step <= runEnd; step++) {
                                int id = source.stateIdAt(cx + step, y, z);
                                if (id == VoxelSource.NULL_STATE || !test.test(id)) continue;
                                if (count == band.length) band = Arrays.copyOf(band, count * 2);
                                band[count++] = pack(step, dy, dz, step * step + rowSquared);
                            }
                            dx = runEnd + 1;
                        }
                    }
                }
            }
            if (count == 0) continue;
            Arrays.sort(band, 0, count);
            for (int i = 0; i < count; i++) {
                long key = band[i];
                int dz = (int) (key & OFFSET_MASK) - OFFSET_BIAS;
                int dy = (int) (key >> OFFSET_BITS & OFFSET_MASK) - OFFSET_BIAS;
                int dx = (int) (key >> (OFFSET_BITS * 2) & OFFSET_MASK) - OFFSET_BIAS;
                int distanceSquared = (int) (key >> (OFFSET_BITS * 3));
                int x = cx + dx;
                int y = cy + dy;
                int z = cz + dz;
                stats.matches++;
                if (!visitor.visit(x, y, z, source.stateIdAt(x, y, z), distanceSquared)) {
                    stats.stopped = true;
                    return;
                }
                if (stats.matches >= maxMatches) {
                    stats.limited = true;
                    return;
                }
            }
        }
    }

    public static int borderTransitions(VoxelSource source, int chunkX, int chunkZ, StateTest a, StateTest b, BorderVisitor visitor) {
        if (source == null || a == null || b == null || visitor == null) throw new IllegalArgumentException("source, matchers and visitor must not be null");
        int baseX = chunkX << 4;
        int baseZ = chunkZ << 4;
        if (!source.isLoaded(baseX, baseZ)) return 0;
        int minY = source.minY();
        int maxY = source.maxY();
        int found = 0;
        for (int sectionY = minY >> 4; sectionY <= (maxY - 1) >> 4; sectionY++) {
            int y0 = sectionY << 4;
            if (source.airOnly(baseX, y0, baseZ)) continue;
            if (!source.mayContain(baseX, y0, baseZ, a)) continue;
            for (int ly = 0; ly < 16; ly++) {
                int y = y0 + ly;
                for (int lz = 0; lz < 16; lz++) {
                    int z = baseZ + lz;
                    for (int lx = 0; lx < 16; lx++) {
                        int x = baseX + lx;
                        int idA = source.stateIdAt(x, y, z);
                        if (idA == VoxelSource.NULL_STATE || !a.test(idA)) continue;
                        for (int face = 0; face < 6; face++) {
                            int nx = x + DX[face];
                            int ny = y + DY[face];
                            int nz = z + DZ[face];
                            if (ny < minY || ny >= maxY) continue;
                            int idB = source.stateIdAt(nx, ny, nz);
                            if (idB == VoxelSource.NULL_STATE || !b.test(idB)) continue;
                            found++;
                            if (!visitor.visit(x, y, z, idA, face, idB)) return -found;
                        }
                    }
                }
            }
        }
        return found;
    }
}

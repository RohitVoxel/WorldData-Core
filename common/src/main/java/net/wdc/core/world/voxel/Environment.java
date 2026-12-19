package net.wdc.core.world.voxel;

import net.wdc.core.api.environment.CaveStatus;
import net.wdc.core.api.environment.EnclosureMetrics;
import net.wdc.core.api.environment.PrecipitationGrid;
import net.wdc.core.api.environment.SurroundingsSummary;
import net.wdc.core.api.spatial.WDCComposition;
import net.wdc.core.world.storage.ColumnHeights;

import java.util.Arrays;

public final class Environment {

    public static final int ROOF_MAX_THICKNESS = 4;
    private static final double SQRT_HALF = Math.sqrt(0.5);
    private static final double[][] RING = {
            {1, 0}, {SQRT_HALF, SQRT_HALF}, {0, 1}, {-SQRT_HALF, SQRT_HALF},
            {-1, 0}, {-SQRT_HALF, -SQRT_HALF}, {0, -1}, {SQRT_HALF, -SQRT_HALF}
    };
    private static final int[] DX = {0, 0, 1, -1, 0, 0};
    private static final int[] DY = {0, 0, 0, 0, 1, -1};
    private static final int[] DZ = {-1, 1, 0, 0, 0, 0};

    private Environment() {}

    public static boolean isOpenSky(VoxelSource source, int x, int y, int z) {
        if (!source.isLoaded(x, z)) return false;
        int motion = source.topY(x, z, ColumnHeights.KIND_MOTION);
        return motion == VoxelSource.UNKNOWN_HEIGHT || motion <= y;
    }

    public static double solarExposure(VoxelSource source, net.wdc.core.world.storage.GlobalBlockStateRegistry registry, int x, int y, int z) {
        if (!source.isLoaded(x, z)) return -1.0;
        int maxY = source.maxY();
        if (y >= maxY - 1) return 1.0;
        int top = source.topY(x, z, ColumnHeights.KIND_SURFACE);
        int limit = top == VoxelSource.UNKNOWN_HEIGHT ? maxY - 1 : Math.min(top, maxY - 1);
        int attenuation = 0;
        for (int cursor = Math.max(y + 1, source.minY()); cursor <= limit; cursor++) {
            int id = source.stateIdAt(x, cursor, z);
            if (id == VoxelSource.NULL_STATE) return -1.0;
            int opacity = net.wdc.core.world.storage.StateDescriptor.lightOpacity(registry.descriptorOf(id));
            if (opacity >= 15) return 0.0;
            attenuation += opacity;
            if (attenuation >= 15) return 0.0;
        }
        return (15 - attenuation) / 15.0;
    }

    public static double skyExposure(VoxelSource source, int x, int y, int z, int radius) {
        if (radius < 0) throw new IllegalArgumentException("radius must not be negative but was " + radius);
        int limit = radius * radius;
        int loaded = 0;
        int open = 0;
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                if (dx * dx + dz * dz > limit) continue;
                if (!source.isLoaded(x + dx, z + dz)) continue;
                loaded++;
                if (isOpenSky(source, x + dx, y, z + dz)) open++;
            }
        }
        return loaded == 0 ? -1.0 : open / (double) loaded;
    }

    public static CaveStatus caveCheck(VoxelSource source, int x, int y, int z, StateTest roofSolid) {
        if (!source.isLoaded(x, z)) return CaveStatus.UNLOADED;
        int motion = source.topY(x, z, ColumnHeights.KIND_MOTION);
        if (motion == VoxelSource.UNKNOWN_HEIGHT || motion <= y) return CaveStatus.OPEN_SKY;
        int noLeaves = source.topY(x, z, ColumnHeights.KIND_NO_LEAVES);
        if (noLeaves == VoxelSource.UNKNOWN_HEIGHT || noLeaves <= y) return CaveStatus.UNDER_CANOPY;
        int maxY = source.maxY();
        int cursor = Math.max(y + 1, source.minY());
        int roofBottom = Integer.MIN_VALUE;
        while (cursor <= noLeaves && cursor < maxY) {
            if (source.airOnly(x, cursor, z)) {
                cursor = (cursor | 15) + 1;
                continue;
            }
            int id = source.stateIdAt(x, cursor, z);
            if (id != VoxelSource.NULL_STATE && roofSolid.test(id)) {
                roofBottom = cursor;
                break;
            }
            cursor++;
        }
        if (roofBottom == Integer.MIN_VALUE) return CaveStatus.OPEN_SKY;
        int thickness = 0;
        for (int yy = roofBottom; yy < maxY && thickness <= ROOF_MAX_THICKNESS; yy++) {
            int id = source.stateIdAt(x, yy, z);
            if (id == VoxelSource.NULL_STATE || !roofSolid.test(id)) break;
            thickness++;
        }
        return thickness <= ROOF_MAX_THICKNESS ? CaveStatus.INDOORS_ROOF : CaveStatus.UNDERGROUND_CAVE;
    }

    public static void precipitationGrid(VoxelSource source, int x, int z, int radius, PrecipitationGrid out) {
        if (source == null || out == null) throw new IllegalArgumentException("source and out must not be null");
        if (radius < 0) throw new IllegalArgumentException("radius must not be negative but was " + radius);
        if (radius > out.capacityRadius()) throw new IllegalArgumentException("the grid holds a radius of at most " + out.capacityRadius() + " but " + radius + " was requested");
        int side = radius * 2 + 1;
        out.radius = radius;
        out.side = side;
        out.centerX = x;
        out.centerZ = z;
        int filled = 0;
        int limit = radius * radius;
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                int index = (dz + radius) * side + dx + radius;
                out.surfaceY[index] = PrecipitationGrid.UNKNOWN;
                out.stateId[index] = PrecipitationGrid.NO_STATE;
                if (dx * dx + dz * dz > limit) continue;
                int wx = x + dx;
                int wz = z + dz;
                if (!source.isLoaded(wx, wz)) continue;
                int top = source.topY(wx, wz, ColumnHeights.KIND_MOTION);
                if (top == VoxelSource.UNKNOWN_HEIGHT) continue;
                out.surfaceY[index] = top;
                out.stateId[index] = source.stateIdAt(wx, top, wz);
                filled++;
            }
        }
        out.filled = filled;
    }

    private static final class FirstSolid implements RayMarcher.Sink {
        final StateTest solid;
        double distance = -1.0;

        FirstSolid(StateTest solid) {
            this.solid = solid;
        }

        @Override
        public boolean visit(int x, int y, int z, int stateId, int face, double tEnter, double tExit) {
            if (!solid.test(stateId)) return false;
            distance = tEnter;
            return true;
        }
    }

    private static double clearance(VoxelSource source, RayMarcher marcher, FirstSolid sink, double ox, double oy, double oz,
                                    double dx, double dy, double dz, double max) {
        sink.distance = -1.0;
        marcher.march(source, ox, oy, oz, dx, dy, dz, max, sink);
        return sink.distance;
    }

    public static void measureEnclosure(VoxelSource source, RayMarcher marcher, int x, int y, int z, int maxRadius, int maxVisited,
                                        StateTest solid, StateTest passable, EnclosureMetrics out) {
        if (source == null || marcher == null || solid == null || passable == null || out == null) throw new IllegalArgumentException("arguments must not be null");
        if (maxRadius < 1) throw new IllegalArgumentException("maxRadius must be at least 1 but was " + maxRadius);
        if (maxVisited < 1) throw new IllegalArgumentException("maxVisited must be at least 1 but was " + maxVisited);
        out.reset();
        out.maxRadius = maxRadius;
        out.maxVisited = maxVisited;
        if (y < source.minY() || y >= source.maxY() || !source.isLoaded(x, z)) return;
        out.loaded = true;
        double cx = x + 0.5;
        double cy = y + 0.5;
        double cz = z + 0.5;
        FirstSolid sink = new FirstSolid(solid);
        out.ceilingHeight = clearance(source, marcher, sink, cx, cy, cz, 0, 1, 0, maxRadius);
        out.floorDistance = clearance(source, marcher, sink, cx, cy, cz, 0, -1, 0, maxRadius);
        double min = Double.MAX_VALUE;
        double max = 0.0;
        double sum = 0.0;
        for (double[] ring : RING) {
            double d = clearance(source, marcher, sink, cx, cy, cz, ring[0], 0, ring[1], maxRadius);
            if (d < 0.0) d = maxRadius;
            min = Math.min(min, d);
            max = Math.max(max, d);
            sum += d;
        }
        out.minWallClearance = min;
        out.maxWallClearance = max;
        out.averageWallClearance = sum / RING.length;
        flood(source, x, y, z, maxRadius, maxVisited, passable, out);
    }

    private static void flood(VoxelSource source, int x, int y, int z, int radius, int maxVisited, StateTest passable, EnclosureMetrics out) {
        int startId = source.stateIdAt(x, y, z);
        if (startId == VoxelSource.NULL_STATE || !passable.test(startId)) return;
        int side = radius * 2 + 1;
        long cube = (long) side * side * side;
        long[] seen = new long[(int) ((cube + 63) >> 6)];
        int[] queue = new int[Math.min(maxVisited, 1024)];
        int head = 0;
        int tail = 0;
        int startIndex = ((radius * side) + radius) * side + radius;
        seen[startIndex >> 6] |= 1L << (startIndex & 63);
        queue[tail++] = startIndex;
        int visited = 1;
        int minX = 0, maxX = 0, minY = 0, maxY = 0, minZ = 0, maxZ = 0;
        boolean escaped = false;
        boolean unloaded = false;
        boolean capped = false;
        int worldMin = source.minY();
        int worldMax = source.maxY();
        while (head < tail && !capped) {
            int packed = queue[head++];
            int dx = packed % side - radius;
            int dz = packed / side % side - radius;
            int dy = packed / (side * side) - radius;
            for (int face = 0; face < 6 && !capped; face++) {
                int ndx = dx + DX[face];
                int ndy = dy + DY[face];
                int ndz = dz + DZ[face];
                if (Math.abs(ndx) > radius || Math.abs(ndy) > radius || Math.abs(ndz) > radius) {
                    escaped = true;
                    continue;
                }
                int nx = x + ndx;
                int ny = y + ndy;
                int nz = z + ndz;
                if (ny < worldMin || ny >= worldMax) {
                    escaped = true;
                    continue;
                }
                if (!source.isLoaded(nx, nz)) {
                    unloaded = true;
                    continue;
                }
                int id = source.stateIdAt(nx, ny, nz);
                if (id == VoxelSource.NULL_STATE || !passable.test(id)) continue;
                int index = ((ndy + radius) * side + ndz + radius) * side + ndx + radius;
                if ((seen[index >> 6] & (1L << (index & 63))) != 0L) continue;
                if (visited >= maxVisited) {
                    capped = true;
                    break;
                }
                seen[index >> 6] |= 1L << (index & 63);
                if (tail == queue.length) queue = Arrays.copyOf(queue, Math.min(maxVisited, queue.length * 2));
                queue[tail++] = index;
                visited++;
                minX = Math.min(minX, ndx);
                maxX = Math.max(maxX, ndx);
                minY = Math.min(minY, ndy);
                maxY = Math.max(maxY, ndy);
                minZ = Math.min(minZ, ndz);
                maxZ = Math.max(maxZ, ndz);
            }
        }
        out.visited = visited;
        out.volume = visited;
        out.escaped = escaped;
        out.touchedUnloaded = unloaded;
        out.capped = capped;
        out.enclosed = !escaped && !unloaded && !capped;
        out.extentX = maxX - minX + 1;
        out.extentY = maxY - minY + 1;
        out.extentZ = maxZ - minZ + 1;
    }

    public static void surroundings(VoxelSource source, int x, int y, int z, int radius, StateTest[] categories, SurroundingsSummary out) {
        if (source == null || categories == null || out == null) throw new IllegalArgumentException("arguments must not be null");
        if (categories.length != SurroundingsSummary.CATEGORIES) throw new IllegalArgumentException("categories must hold " + SurroundingsSummary.CATEGORIES + " entries");
        if (radius < 0) throw new IllegalArgumentException("radius must not be negative but was " + radius);
        out.reset();
        out.radius = radius;
        WDCComposition composition = new WDCComposition();
        Composition.tally(source, x - radius, y - radius, z - radius, x + radius, y + radius, z + radius, composition);
        for (int i = 0; i < composition.distinct; i++) {
            int id = composition.stateIds[i];
            for (int c = 0; c < categories.length; c++) if (categories[c] != null && categories[c].test(id)) out.counts[c] += composition.counts[i];
        }
        out.total = (int) Math.min(Integer.MAX_VALUE, composition.total);
        out.loadedColumns = composition.loadedColumns;
        out.unloadedColumns = composition.unloadedColumns;
        if (source.isLoaded(x, z)) {
            int motion = source.topY(x, z, ColumnHeights.KIND_MOTION);
            out.undergroundDepth = motion == VoxelSource.UNKNOWN_HEIGHT ? 0 : Math.max(0, motion - y);
            out.skyExposed = isOpenSky(source, x, y, z);
        }
        biomeWeights(source, x, y, z, radius, out);
    }

    private static void biomeWeights(VoxelSource source, int x, int y, int z, int radius, SurroundingsSummary out) {
        BiomePalette palette = source.biomes();
        if (palette == null) return;
        int minY = Math.max(y - radius, source.minY());
        int maxY = Math.min(y + radius, source.maxY() - 1);
        if (minY > maxY) return;
        IntCounts counts = new IntCounts();
        for (int qy = minY >> 2; qy <= maxY >> 2; qy++) {
            for (int qz = (z - radius) >> 2; qz <= (z + radius) >> 2; qz++) {
                for (int qx = (x - radius) >> 2; qx <= (x + radius) >> 2; qx++) {
                    int index = source.biomeAt(qx << 2, qy << 2, qz << 2);
                    if (index >= 0) counts.increment(index);
                }
            }
        }
        int distinct = counts.size();
        int[] keys = new int[distinct];
        int[] values = new int[distinct];
        counts.copyTo(keys, values);
        Integer[] order = new Integer[distinct];
        for (int i = 0; i < distinct; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> values[b] != values[a] ? Integer.compare(values[b], values[a]) : Integer.compare(keys[a], keys[b]));
        out.biomeIds = new String[distinct];
        out.biomeCounts = new int[distinct];
        for (int i = 0; i < distinct; i++) {
            out.biomeIds[i] = palette.id(keys[order[i]]);
            out.biomeCounts[i] = values[order[i]];
        }
    }
}

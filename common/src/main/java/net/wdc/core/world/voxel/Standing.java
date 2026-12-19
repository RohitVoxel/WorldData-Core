package net.wdc.core.world.voxel;

import net.wdc.core.api.environment.CaveStatus;
import net.wdc.core.api.spatial.RaycastResult;
import net.wdc.core.api.spatial.RaycastStatus;
import net.wdc.core.api.spatial.SpawnCandidates;
import net.wdc.core.api.spatial.LineOfSight;
import net.wdc.core.api.terrain.ClearanceReport;
import net.wdc.core.api.terrain.FootprintMetrics;
import net.wdc.core.api.terrain.SafeSpotResult;
import net.wdc.core.api.terrain.SiteResult;
import net.wdc.core.api.terrain.SurfaceSpot;
import net.wdc.core.api.terrain.ZoneKind;
import net.wdc.core.world.storage.ColumnHeights;

import java.util.Arrays;
import java.util.PriorityQueue;
import java.util.function.IntUnaryOperator;

public final class Standing {

    private Standing() {}

    public static boolean canStand(VoxelSource source, int x, int feetY, int z, int height, StateTest floor, StateTest body) {
        if (feetY - 1 < source.minY() || feetY + height > source.maxY()) return false;
        int below = source.stateIdAt(x, feetY - 1, z);
        if (below == VoxelSource.NULL_STATE || !floor.test(below)) return false;
        for (int i = 0; i < height; i++) {
            int id = source.stateIdAt(x, feetY + i, z);
            if (id == VoxelSource.NULL_STATE || !body.test(id)) return false;
        }
        return true;
    }

    private interface FeetSink {
        void accept(int feetY);
    }

    private static void scanColumn(VoxelSource source, int x, int z, int low, int high, int headroom, StateTest floor, StateTest body, boolean airBody, FeetSink sink) {
        int run = 0;
        int y = high;
        while (y >= low) {
            if (airBody && (y & 15) == 15 && y - 15 >= low && source.airOnly(x, y, z)) {
                run += 16;
                y -= 16;
                continue;
            }
            int id = source.stateIdAt(x, y, z);
            if (id == VoxelSource.NULL_STATE) {
                run = 0;
                y--;
                continue;
            }
            if (run >= headroom && floor.test(id)) sink.accept(y + 1);
            if (body.test(id)) run++;
            else run = 0;
            y--;
        }
    }

    public static void spawnCandidates(VoxelSource source, int cx, int cy, int cz, int radius, int minY, int maxY, int headroom, StateTest floor, StateTest body,
                                       int maxBlockLight, int maxSkyLight, int maxResults, SpawnCandidates out) {
        if (source == null || floor == null || body == null || out == null) throw new IllegalArgumentException("source, floor, body and out must not be null");
        if (headroom < 1) throw new IllegalArgumentException("headroom must be at least 1 but was " + headroom);
        if (maxResults < 1) throw new IllegalArgumentException("maxResults must be at least 1 but was " + maxResults);
        out.reset();
        int low = Math.max(minY, source.minY() + 1);
        int high = Math.min(maxY, source.maxY() - 1);
        boolean airBody = body.test(source.airStateId());
        PriorityQueue<long[]> best = new PriorityQueue<>((a, b) -> {
            for (int i = 0; i < 4; i++) {
                int c = Long.compare(b[i], a[i]);
                if (c != 0) return c;
            }
            return 0;
        });
        long r2 = (long) radius * radius;
        boolean[] more = new boolean[1];
        int[] unknown = new int[1];
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                if ((long) dx * dx + (long) dz * dz > r2) continue;
                int x = cx + dx;
                int z = cz + dz;
                if (!source.isLoaded(x, z)) {
                    out.unloadedColumns++;
                    continue;
                }
                out.columnsScanned++;
                int ddx = dx;
                int ddz = dz;
                scanColumn(source, x, z, low, high, headroom, floor, body, airBody, feet -> {
                    if (maxBlockLight >= 0 || maxSkyLight >= 0) {
                        int block = source.blockLight(x, feet, z);
                        int sky = source.skyLight(x, feet, z);
                        if ((maxBlockLight >= 0 && block < 0) || (maxSkyLight >= 0 && sky < 0)) unknown[0]++;
                        if (maxBlockLight >= 0 && block > maxBlockLight) return;
                        if (maxSkyLight >= 0 && sky > maxSkyLight) return;
                    }
                    long dy = feet - cy;
                    long d2 = (long) ddx * ddx + (long) ddz * ddz + dy * dy;
                    long[] entry = {d2, x, feet, z};
                    if (best.size() < maxResults) {
                        best.add(entry);
                        return;
                    }
                    more[0] = true;
                    long[] worst = best.peek();
                    boolean better = false;
                    for (int i = 0; i < 4; i++) {
                        if (entry[i] != worst[i]) {
                            better = entry[i] < worst[i];
                            break;
                        }
                    }
                    if (better) {
                        best.poll();
                        best.add(entry);
                    }
                });
            }
        }
        long[][] ordered = best.toArray(new long[0][]);
        Arrays.sort(ordered, (a, b) -> {
            for (int i = 0; i < 4; i++) {
                int c = Long.compare(a[i], b[i]);
                if (c != 0) return c;
            }
            return 0;
        });
        out.ensure(ordered.length);
        for (int i = 0; i < ordered.length; i++) {
            out.distanceSquared[i] = (int) Math.min(Integer.MAX_VALUE, ordered[i][0]);
            out.x[i] = (int) ordered[i][1];
            out.y[i] = (int) ordered[i][2];
            out.z[i] = (int) ordered[i][3];
        }
        out.count = ordered.length;
        out.capped = more[0];
        out.lightUnknown = unknown[0];
    }

    public static int lineOfSight(VoxelSource source, RayMarcher marcher, double ox, double oy, double oz, double[] targets, int count, StateTest blockers, double maxDistance, byte[] out) {
        if (source == null || marcher == null || targets == null || blockers == null || out == null) throw new IllegalArgumentException("arguments must not be null");
        if (count < 0 || targets.length < count * 3 || out.length < count) throw new IllegalArgumentException("targets or out are too small for " + count + " targets");
        RaycastResult result = new RaycastResult();
        for (int i = 0; i < count; i++) {
            double tx = targets[i * 3];
            double ty = targets[i * 3 + 1];
            double tz = targets[i * 3 + 2];
            double dx = tx - ox;
            double dy = ty - oy;
            double dz = tz - oz;
            double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (Double.isNaN(distance) || Double.isInfinite(distance)) throw new IllegalArgumentException("target " + i + " is not finite");
            if (distance > maxDistance) {
                out[i] = LineOfSight.TOO_FAR;
                continue;
            }
            if (distance == 0.0) {
                out[i] = LineOfSight.CLEAR;
                continue;
            }
            Raycasts.raycast(source, marcher, ox, oy, oz, dx, dy, dz, distance, blockers, result);
            if (result.status == RaycastStatus.HIT) {
                boolean atTarget = result.x == (int) Math.floor(tx) && result.y == (int) Math.floor(ty) && result.z == (int) Math.floor(tz);
                out[i] = atTarget ? LineOfSight.CLEAR : LineOfSight.BLOCKED;
            } else if (result.status == RaycastStatus.MISS) {
                out[i] = LineOfSight.CLEAR;
            } else {
                out[i] = LineOfSight.UNLOADED;
            }
        }
        return count;
    }

    public static ZoneKind zone(VoxelSource source, int x, int y, int z, StateTest roofSolid, IntUnaryOperator fluidKind) {
        if (!source.isLoaded(x, z)) return ZoneKind.UNLOADED;
        if (y < source.minY() || y >= source.maxY()) return ZoneKind.OUT_OF_WORLD;
        int id = source.stateIdAt(x, y, z);
        if (id == VoxelSource.NULL_STATE) return ZoneKind.UNLOADED;
        int kind = fluidKind.applyAsInt(id);
        if (kind == StateRules.FLUID_WATER) return ZoneKind.UNDERWATER;
        if (kind == StateRules.FLUID_LAVA) return ZoneKind.IN_LAVA;
        if (kind != StateRules.FLUID_NONE) return ZoneKind.IN_FLUID;
        CaveStatus status = Environment.caveCheck(source, x, y, z, roofSolid);
        return switch (status) {
            case OPEN_SKY -> ZoneKind.OPEN_SURFACE;
            case UNDER_CANOPY -> ZoneKind.FOREST_CANOPY;
            case INDOORS_ROOF -> ZoneKind.INDOORS;
            case UNDERGROUND_CAVE -> ZoneKind.UNDERGROUND;
            case UNLOADED -> ZoneKind.UNLOADED;
        };
    }

    private static int ground(VoxelSource source, int x, int z) {
        return source.topY(x, z, ColumnHeights.KIND_NO_LEAVES);
    }

    public static void footprint(VoxelSource source, int minX, int minZ, int maxX, int maxZ, StateTest fluid, StateTest lava, FootprintMetrics out) {
        if (source == null || fluid == null || lava == null || out == null) throw new IllegalArgumentException("arguments must not be null");
        out.reset();
        int width = maxX - minX + 1;
        int depth = maxZ - minZ + 1;
        int[] heights = new int[width * depth];
        Arrays.fill(heights, VoxelSource.UNKNOWN_HEIGHT);
        long sum = 0L;
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (int z = minZ; z <= maxZ; z++) {
            for (int x = minX; x <= maxX; x++) {
                int h = source.isLoaded(x, z) ? ground(source, x, z) : VoxelSource.UNKNOWN_HEIGHT;
                if (h == VoxelSource.UNKNOWN_HEIGHT || h < source.minY()) {
                    out.unloadedColumns++;
                    continue;
                }
                out.loadedColumns++;
                heights[(z - minZ) * width + (x - minX)] = h;
                sum += h;
                if (h < min) min = h;
                if (h > max) max = h;
                int id = source.stateIdAt(x, h, z);
                if (id != VoxelSource.NULL_STATE) {
                    if (fluid.test(id)) out.fluidColumns++;
                    if (lava.test(id)) out.lavaColumns++;
                }
                int motion = source.topY(x, z, ColumnHeights.KIND_MOTION);
                if (motion != VoxelSource.UNKNOWN_HEIGHT && motion > h) out.treeColumns++;
            }
        }
        if (out.loadedColumns == 0) return;
        out.minGround = min;
        out.maxGround = max;
        out.range = max - min;
        out.meanGround = (double) sum / out.loadedColumns;
        int step = 0;
        for (int z = 0; z < depth; z++) {
            for (int x = 0; x < width; x++) {
                int h = heights[z * width + x];
                if (h == VoxelSource.UNKNOWN_HEIGHT) continue;
                if (x > 0 && heights[z * width + x - 1] != VoxelSource.UNKNOWN_HEIGHT) step = Math.max(step, Math.abs(h - heights[z * width + x - 1]));
                if (z > 0 && heights[(z - 1) * width + x] != VoxelSource.UNKNOWN_HEIGHT) step = Math.max(step, Math.abs(h - heights[(z - 1) * width + x]));
            }
        }
        out.maxStep = step;
    }

    private static void window(int[] in, int n, int k, boolean max, int[] out) {
        int[] deque = new int[n];
        int head = 0;
        int tail = 0;
        for (int i = 0; i < n; i++) {
            while (tail > head && (max ? in[deque[tail - 1]] <= in[i] : in[deque[tail - 1]] >= in[i])) tail--;
            deque[tail++] = i;
            if (deque[head] <= i - k) head++;
            if (i >= k - 1) out[i - k + 1] = in[deque[head]];
        }
    }

    public static void flatSite(VoxelSource source, int cx, int cz, int radius, int sizeX, int sizeZ, int maxRange, StateTest fluid, boolean allowFluid, SiteResult out) {
        if (source == null || fluid == null || out == null) throw new IllegalArgumentException("source, fluid and out must not be null");
        if (sizeX < 1 || sizeZ < 1) throw new IllegalArgumentException("the footprint must be at least 1x1");
        if (maxRange < 0) throw new IllegalArgumentException("maxRange must not be negative");
        out.reset();
        int w = radius * 2 + 1;
        if (sizeX > w || sizeZ > w) return;
        int minX = cx - radius;
        int minZ = cz - radius;
        int[] heights = new int[w * w];
        int[] bad = new int[(w + 1) * (w + 1)];
        for (int z = 0; z < w; z++) {
            for (int x = 0; x < w; x++) {
                int wx = minX + x;
                int wz = minZ + z;
                int h = source.isLoaded(wx, wz) ? ground(source, wx, wz) : VoxelSource.UNKNOWN_HEIGHT;
                boolean unusable = false;
                if (h == VoxelSource.UNKNOWN_HEIGHT || h < source.minY()) {
                    out.unloadedColumns++;
                    unusable = true;
                    h = 0;
                } else if (!allowFluid) {
                    int id = source.stateIdAt(wx, h, wz);
                    if (id == VoxelSource.NULL_STATE || fluid.test(id)) unusable = true;
                }
                if (unusable) out.unusableColumns++;
                heights[z * w + x] = h;
                bad[(z + 1) * (w + 1) + x + 1] = (unusable ? 1 : 0) + bad[z * (w + 1) + x + 1] + bad[(z + 1) * (w + 1) + x] - bad[z * (w + 1) + x];
            }
        }
        int nx = w - sizeX + 1;
        int nz = w - sizeZ + 1;
        int[][] rowMin = new int[w][nx];
        int[][] rowMax = new int[w][nx];
        int[] line = new int[w];
        for (int z = 0; z < w; z++) {
            System.arraycopy(heights, z * w, line, 0, w);
            window(line, w, sizeX, false, rowMin[z]);
            window(line, w, sizeX, true, rowMax[z]);
        }
        int[] colMin = new int[nz];
        int[] colMax = new int[nz];
        int[] vector = new int[w];
        long bestD2 = Long.MAX_VALUE;
        for (int x = 0; x < nx; x++) {
            for (int z = 0; z < w; z++) vector[z] = rowMin[z][x];
            window(vector, w, sizeZ, false, colMin);
            for (int z = 0; z < w; z++) vector[z] = rowMax[z][x];
            window(vector, w, sizeZ, true, colMax);
            for (int z = 0; z < nz; z++) {
                out.windowsTested++;
                int blocked = bad[(z + sizeZ) * (w + 1) + x + sizeX] - bad[z * (w + 1) + x + sizeX] - bad[(z + sizeZ) * (w + 1) + x] + bad[z * (w + 1) + x];
                if (blocked != 0) continue;
                int range = colMax[z] - colMin[z];
                if (range > maxRange) continue;
                long centerX2 = 2L * (minX + x) + sizeX - 1 - 2L * cx;
                long centerZ2 = 2L * (minZ + z) + sizeZ - 1 - 2L * cz;
                long d2 = centerX2 * centerX2 + centerZ2 * centerZ2;
                boolean better = d2 < bestD2 || (d2 == bestD2 && (minZ + z < out.z || (minZ + z == out.z && minX + x < out.x)));
                if (!better) continue;
                bestD2 = d2;
                out.found = true;
                out.x = minX + x;
                out.z = minZ + z;
                out.minGround = colMin[z];
                out.maxGround = colMax[z];
                out.range = range;
                out.distanceSquared = (int) Math.min(Integer.MAX_VALUE, d2 / 4L);
            }
        }
    }

    public static void clearance(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, StateTest obstruction, StateTest support, ClearanceReport out) {
        if (source == null || obstruction == null || out == null) throw new IllegalArgumentException("source, obstruction and out must not be null");
        out.reset();
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    int id = source.stateIdAt(x, y, z);
                    if (id == VoxelSource.NULL_STATE) {
                        out.unloadedCells++;
                        continue;
                    }
                    if (!obstruction.test(id)) continue;
                    if (out.obstructions == 0L) {
                        out.firstX = x;
                        out.firstY = y;
                        out.firstZ = z;
                    }
                    out.obstructions++;
                }
            }
        }
        for (int z = minZ; z <= maxZ; z++) {
            for (int x = minX; x <= maxX; x++) {
                out.columns++;
                if (support == null || minY - 1 < source.minY()) continue;
                int id = source.stateIdAt(x, minY - 1, z);
                if (id != VoxelSource.NULL_STATE && support.test(id)) out.supportedColumns++;
            }
        }
        out.clear = out.obstructions == 0L && out.unloadedCells == 0L;
    }

    public static void surface(VoxelSource source, int x, int z, StateTest solid, StateTest fluid, SurfaceSpot out) {
        if (source == null || solid == null || fluid == null || out == null) throw new IllegalArgumentException("arguments must not be null");
        out.reset();
        if (!source.isLoaded(x, z)) {
            out.status = SurfaceSpot.UNLOADED;
            return;
        }
        int y = ground(source, x, z);
        if (y == VoxelSource.UNKNOWN_HEIGHT) {
            out.status = SurfaceSpot.UNLOADED;
            return;
        }
        int minY = source.minY();
        if (y >= source.maxY()) y = source.maxY() - 1;
        while (y >= minY) {
            int id = source.stateIdAt(x, y, z);
            if (id == VoxelSource.NULL_STATE) {
                out.status = SurfaceSpot.UNLOADED;
                return;
            }
            if (solid.test(id)) {
                out.status = SurfaceSpot.FOUND;
                out.groundY = y;
                out.standY = y + 1;
                out.stateId = id;
                return;
            }
            if (fluid.test(id)) {
                if (out.fluidDepth == 0) out.fluidTopY = y;
                out.fluidDepth++;
            }
            y--;
        }
        out.status = SurfaceSpot.NO_GROUND;
    }

    public static void safeSpot(VoxelSource source, int x, int y, int z, int radius, int vertical, int height, StateTest floor, StateTest body, SafeSpotResult out) {
        if (source == null || floor == null || body == null || out == null) throw new IllegalArgumentException("arguments must not be null");
        if (height < 1) throw new IllegalArgumentException("height must be at least 1 but was " + height);
        out.reset();
        long best = Long.MAX_VALUE;
        for (int ring = 0; ring <= radius; ring++) {
            if ((long) ring * ring > best) break;
            for (int dz = -ring; dz <= ring; dz++) {
                for (int dx = -ring; dx <= ring; dx++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int px = x + dx;
                    int pz = z + dz;
                    if (!source.isLoaded(px, pz)) {
                        out.unloadedColumns++;
                        continue;
                    }
                    out.columnsScanned++;
                    for (int k = 0; k <= vertical; k++) {
                        int feet = Integer.MIN_VALUE;
                        if (canStand(source, px, y + k, pz, height, floor, body)) feet = y + k;
                        else if (k > 0 && canStand(source, px, y - k, pz, height, floor, body)) feet = y - k;
                        if (feet == Integer.MIN_VALUE) continue;
                        long d2 = (long) dx * dx + (long) dz * dz + (long) (feet - y) * (feet - y);
                        if (d2 < best) {
                            best = d2;
                            out.found = true;
                            out.x = px;
                            out.y = feet;
                            out.z = pz;
                            out.distanceSquared = (int) Math.min(Integer.MAX_VALUE, d2);
                        }
                        break;
                    }
                }
            }
        }
    }
}

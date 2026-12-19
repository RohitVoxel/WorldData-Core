package net.wdc.core.world.voxel;

import net.wdc.core.api.spatial.FloodResult;
import net.wdc.core.api.spatial.FloodVisitor;
import net.wdc.core.api.spatial.StructureReport;

import java.util.Arrays;

public final class Flood {

    public static final int[] DX;
    public static final int[] DY;
    public static final int[] DZ;

    static {
        int[] dx = new int[26];
        int[] dy = new int[26];
        int[] dz = new int[26];
        int n = 0;
        int[][] faces = {{0, 0, -1}, {0, 0, 1}, {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};
        for (int[] f : faces) {
            dx[n] = f[0];
            dy[n] = f[1];
            dz[n] = f[2];
            n++;
        }
        for (int ring = 2; ring <= 3; ring++) {
            for (int x = -1; x <= 1; x++) {
                for (int y = -1; y <= 1; y++) {
                    for (int z = -1; z <= 1; z++) {
                        int nonZero = (x != 0 ? 1 : 0) + (y != 0 ? 1 : 0) + (z != 0 ? 1 : 0);
                        if (nonZero != ring) continue;
                        dx[n] = x;
                        dy[n] = y;
                        dz[n] = z;
                        n++;
                    }
                }
            }
        }
        DX = dx;
        DY = dy;
        DZ = dz;
    }

    private Flood() {}

    private static int neighbours(int connectivity) {
        if (connectivity != FloodResult.FACES && connectivity != FloodResult.EDGES && connectivity != FloodResult.CORNERS) {
            throw new IllegalArgumentException("connectivity must be 6, 18 or 26 but was " + connectivity);
        }
        return connectivity;
    }

    public static void fill(VoxelSource source, int sx, int sy, int sz, StateTest pass, int connectivity, int maxVisited, FloodVisitor visitor, FloodResult out) {
        if (source == null || pass == null || out == null) throw new IllegalArgumentException("source, pass and out must not be null");
        if (maxVisited < 1) throw new IllegalArgumentException("maxVisited must be at least 1 but was " + maxVisited);
        int count = neighbours(connectivity);
        out.reset();
        int minY = source.minY();
        int maxY = source.maxY();
        if (sy < minY || sy >= maxY) {
            out.startRejected = true;
            return;
        }
        if (!source.isLoaded(sx, sz)) {
            out.startRejected = true;
            out.touchedUnloaded = true;
            return;
        }
        int startId = source.stateIdAt(sx, sy, sz);
        if (startId == VoxelSource.NULL_STATE || !pass.test(startId)) {
            out.startRejected = true;
            return;
        }
        LongIndex seen = new LongIndex(Math.min(maxVisited, 4096));
        long[] queue = new long[256];
        int[] depth = new int[256];
        int head = 0;
        int tail = 0;
        long first = PosPack.pack(sx, sy, sz);
        seen.putIfAbsent(first, 0);
        queue[tail] = first;
        depth[tail++] = 0;
        accept(out, sx, sy, sz, 0, first);
        if (visitor != null && !visitor.visit(sx, sy, sz, startId, 0)) {
            out.stopped = true;
            return;
        }
        while (head < tail) {
            long packed = queue[head];
            int d = depth[head++];
            int x = PosPack.x(packed);
            int y = PosPack.y(packed);
            int z = PosPack.z(packed);
            for (int n = 0; n < count; n++) {
                int nx = x + DX[n];
                int ny = y + DY[n];
                int nz = z + DZ[n];
                if (ny < minY || ny >= maxY) continue;
                int id = source.stateIdAt(nx, ny, nz);
                if (id == VoxelSource.NULL_STATE) {
                    out.touchedUnloaded = true;
                    continue;
                }
                if (!pass.test(id)) continue;
                long key = PosPack.pack(nx, ny, nz);
                if (seen.contains(key)) continue;
                if (tail >= maxVisited) {
                    out.capped = true;
                    continue;
                }
                seen.putIfAbsent(key, tail);
                if (tail == queue.length) {
                    queue = Arrays.copyOf(queue, tail * 2);
                    depth = Arrays.copyOf(depth, tail * 2);
                }
                queue[tail] = key;
                depth[tail++] = d + 1;
                accept(out, nx, ny, nz, d + 1, key);
                if (visitor != null && !visitor.visit(nx, ny, nz, id, d + 1)) {
                    out.stopped = true;
                    return;
                }
            }
        }
    }

    private static void accept(FloodResult out, int x, int y, int z, int depth, long packed) {
        out.visited++;
        if (depth > out.maxDepth) out.maxDepth = depth;
        if (x < out.minX) out.minX = x;
        if (y < out.minY) out.minY = y;
        if (z < out.minZ) out.minZ = z;
        if (x > out.maxX) out.maxX = x;
        if (y > out.maxY) out.maxY = y;
        if (z > out.maxZ) out.maxZ = z;
        out.add(packed);
    }

    public static void drainOrder(VoxelSource source, int sx, int sy, int sz, StateTest sameFluid, StateTest sourcesOnly, int maxVisited, FloodResult out) {
        if (out == null) throw new IllegalArgumentException("out must not be null");
        if (maxVisited > (1 << 20)) throw new IllegalArgumentException("maxVisited must be at most " + (1 << 20) + " but was " + maxVisited);
        FloodResult body = FloodResult.collecting();
        fill(source, sx, sy, sz, sameFluid, FloodResult.FACES, maxVisited, null, body);
        out.reset();
        out.visited = body.visited;
        out.maxDepth = body.maxDepth;
        out.minX = body.minX;
        out.minY = body.minY;
        out.minZ = body.minZ;
        out.maxX = body.maxX;
        out.maxY = body.maxY;
        out.maxZ = body.maxZ;
        out.capped = body.capped;
        out.touchedUnloaded = body.touchedUnloaded;
        out.startRejected = body.startRejected;
        if (body.startRejected || body.count() == 0) return;
        int n = body.count();
        long[] keys = new long[n];
        int kept = 0;
        long[] byIndex = new long[n];
        for (int i = 0; i < n; i++) {
            long packed = body.packedAt(i);
            byIndex[i] = packed;
            if (sourcesOnly != null) {
                int id = source.stateIdAt(PosPack.x(packed), PosPack.y(packed), PosPack.z(packed));
                if (id == VoxelSource.NULL_STATE || !sourcesOnly.test(id)) continue;
            }
            int y = PosPack.y(packed);
            long dx = PosPack.x(packed) - sx;
            long dz = PosPack.z(packed) - sz;
            long rank = Math.min(2047L, Math.max(0L, (long) body.maxY - y));
            long dist = Math.min(0xFFFFFFFFL, dx * dx + dz * dz);
            keys[kept++] = (rank << 52) | (dist << 20) | i;
        }
        Arrays.sort(keys, 0, kept);
        if (!out.isCollecting()) return;
        for (int i = 0; i < kept; i++) out.add(byIndex[(int) (keys[i] & 0xFFFFF)]);
    }

    public static void structure(VoxelSource source, int sx, int sy, int sz, StateTest member, int connectivity, int maxVisited, StructureReport out) {
        if (out == null) throw new IllegalArgumentException("out must not be null");
        out.reset();
        IntCounts counts = new IntCounts();
        FloodResult flood = new FloodResult();
        fill(source, sx, sy, sz, member, connectivity, maxVisited, (x, y, z, id, depth) -> {
            counts.increment(id);
            return true;
        }, flood);
        out.blocks = flood.visited;
        out.minX = flood.minX;
        out.minY = flood.minY;
        out.minZ = flood.minZ;
        out.maxX = flood.maxX;
        out.maxY = flood.maxY;
        out.maxZ = flood.maxZ;
        out.capped = flood.capped;
        out.touchedUnloaded = flood.touchedUnloaded;
        out.startRejected = flood.startRejected;
        out.distinct = counts.size();
        out.stateIds = new int[out.distinct];
        out.counts = new int[out.distinct];
        counts.copyTo(out.stateIds, out.counts);
    }
}

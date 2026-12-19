package net.wdc.core.world.voxel;

import net.wdc.core.api.network.PipeNetwork;
import net.wdc.core.api.network.PipePath;

import java.util.Arrays;

public final class Pipes {

    private static final int[] DX = Flood.DX;
    private static final int[] DY = Flood.DY;
    private static final int[] DZ = Flood.DZ;

    private Pipes() {}

    public static void trace(VoxelSource source, int sx, int sy, int sz, StateTest conductors, StateTest terminals, int maxNodes, PipeNetwork out) {
        if (source == null || conductors == null || out == null) throw new IllegalArgumentException("source, conductors and out must not be null");
        if (maxNodes < 1) throw new IllegalArgumentException("maxNodes must be at least 1 but was " + maxNodes);
        out.reset();
        out.load(new long[0], new byte[0], 0, new long[0], 0);
        int minY = source.minY();
        int maxY = source.maxY();
        if (sy < minY || sy >= maxY || !source.isLoaded(sx, sz)) {
            out.startRejected = true;
            out.touchedUnloaded = !source.isLoaded(sx, sz);
            return;
        }
        int startId = source.stateIdAt(sx, sy, sz);
        if (startId == VoxelSource.NULL_STATE || !conductors.test(startId)) {
            out.startRejected = true;
            return;
        }
        LongIndex seen = new LongIndex(Math.min(maxNodes, 4096));
        LongIndex terminalSet = new LongIndex(16);
        long[] nodes = new long[64];
        long[] terminalList = new long[16];
        int terminalCount = 0;
        int count = 0;
        long first = PosPack.pack(sx, sy, sz);
        seen.putIfAbsent(first, 0);
        nodes[count++] = first;
        int head = 0;
        while (head < count) {
            long packed = nodes[head++];
            int x = PosPack.x(packed);
            int y = PosPack.y(packed);
            int z = PosPack.z(packed);
            for (int n = 0; n < 6; n++) {
                int nx = x + DX[n];
                int ny = y + DY[n];
                int nz = z + DZ[n];
                if (ny < minY || ny >= maxY) continue;
                int id = source.stateIdAt(nx, ny, nz);
                if (id == VoxelSource.NULL_STATE) {
                    out.touchedUnloaded = true;
                    continue;
                }
                long key = PosPack.pack(nx, ny, nz);
                if (conductors.test(id)) {
                    if (seen.contains(key)) continue;
                    if (count >= maxNodes) {
                        out.capped = true;
                        continue;
                    }
                    seen.putIfAbsent(key, count);
                    if (count == nodes.length) nodes = Arrays.copyOf(nodes, count * 2);
                    nodes[count++] = key;
                } else if (terminals != null && terminals.test(id) && terminalSet.putIfAbsent(key, 0)) {
                    if (terminalCount == terminalList.length) terminalList = Arrays.copyOf(terminalList, terminalCount * 2);
                    terminalList[terminalCount++] = key;
                }
            }
        }
        byte[] degrees = new byte[count];
        int endpoints = 0;
        int junctions = 0;
        for (int i = 0; i < count; i++) {
            int x = PosPack.x(nodes[i]);
            int y = PosPack.y(nodes[i]);
            int z = PosPack.z(nodes[i]);
            int degree = 0;
            for (int n = 0; n < 6; n++) if (seen.contains(PosPack.pack(x + DX[n], y + DY[n], z + DZ[n]))) degree++;
            degrees[i] = (byte) degree;
            if (degree <= 1) endpoints++;
            if (degree >= 3) junctions++;
            if (x < out.minX) out.minX = x;
            if (y < out.minY) out.minY = y;
            if (z < out.minZ) out.minZ = z;
            if (x > out.maxX) out.maxX = x;
            if (y > out.maxY) out.maxY = y;
            if (z > out.maxZ) out.maxZ = z;
        }
        out.load(nodes, degrees, count, terminalList, terminalCount);
        out.endpoints = endpoints;
        out.junctions = junctions;
    }

    public static void shortestPath(VoxelSource source, int fx, int fy, int fz, int tx, int ty, int tz, StateTest conductors, StateTest terminals, int maxNodes, PipePath out) {
        if (source == null || conductors == null || out == null) throw new IllegalArgumentException("source, conductors and out must not be null");
        if (maxNodes < 1) throw new IllegalArgumentException("maxNodes must be at least 1 but was " + maxNodes);
        out.reset();
        int minY = source.minY();
        int maxY = source.maxY();
        if (!allowed(source, fx, fy, fz, conductors, terminals, minY, maxY, out) || !allowed(source, tx, ty, tz, conductors, terminals, minY, maxY, out)) {
            out.endpointRejected = true;
            return;
        }
        long from = PosPack.pack(fx, fy, fz);
        long to = PosPack.pack(tx, ty, tz);
        if (from == to) {
            out.load(new long[]{from}, 1);
            out.found = true;
            out.visited = 1;
            return;
        }
        LongIndex seen = new LongIndex(Math.min(maxNodes, 4096));
        long[] queue = new long[64];
        int[] parent = new int[64];
        int count = 0;
        seen.putIfAbsent(from, 0);
        queue[count] = from;
        parent[count++] = -1;
        int head = 0;
        int goal = -1;
        while (head < count && goal < 0) {
            int current = head++;
            long packed = queue[current];
            int x = PosPack.x(packed);
            int y = PosPack.y(packed);
            int z = PosPack.z(packed);
            for (int n = 0; n < 6; n++) {
                int nx = x + DX[n];
                int ny = y + DY[n];
                int nz = z + DZ[n];
                if (ny < minY || ny >= maxY) continue;
                long key = PosPack.pack(nx, ny, nz);
                if (seen.contains(key)) continue;
                int id = source.stateIdAt(nx, ny, nz);
                if (id == VoxelSource.NULL_STATE) {
                    out.touchedUnloaded = true;
                    continue;
                }
                boolean isConductor = conductors.test(id);
                boolean isTarget = key == to;
                if (!isConductor && !(isTarget && terminals != null && terminals.test(id))) continue;
                if (count >= maxNodes) {
                    out.capped = true;
                    continue;
                }
                seen.putIfAbsent(key, count);
                if (count == queue.length) {
                    queue = Arrays.copyOf(queue, count * 2);
                    parent = Arrays.copyOf(parent, count * 2);
                }
                queue[count] = key;
                parent[count] = current;
                if (isTarget) goal = count;
                count++;
                if (isTarget) break;
            }
        }
        out.visited = count;
        if (goal < 0) return;
        int length = 0;
        for (int i = goal; i >= 0; i = parent[i]) length++;
        long[] path = new long[length];
        int slot = length - 1;
        for (int i = goal; i >= 0; i = parent[i]) path[slot--] = queue[i];
        out.load(path, length);
        out.found = true;
    }

    private static boolean allowed(VoxelSource source, int x, int y, int z, StateTest conductors, StateTest terminals, int minY, int maxY, PipePath out) {
        if (y < minY || y >= maxY) return false;
        int id = source.stateIdAt(x, y, z);
        if (id == VoxelSource.NULL_STATE) {
            out.touchedUnloaded = true;
            return false;
        }
        return conductors.test(id) || (terminals != null && terminals.test(id));
    }
}

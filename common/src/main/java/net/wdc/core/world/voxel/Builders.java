package net.wdc.core.world.voxel;

import net.wdc.core.api.spatial.DiffSummary;
import net.wdc.core.api.spatial.DiffVisitor;
import net.wdc.core.api.spatial.ScanShape;
import net.wdc.core.api.spatial.ScanStep;
import net.wdc.core.api.spatial.StateVisitor;
import net.wdc.core.api.spatial.WDCRegionPalette;

public final class Builders {

    private Builders() {}

    public static DiffSummary diff(VoxelSource a, VoxelSource b, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, StateTest airLike, DiffVisitor visitor) {
        if (a == null || b == null) throw new IllegalArgumentException("both sources must not be null");
        int lowY = Math.max(minY, Math.max(a.minY(), b.minY()));
        int highY = Math.min(maxY, Math.min(a.maxY(), b.maxY()) - 1);
        long compared = 0L;
        long different = 0L;
        long unloaded = 0L;
        if (lowY > highY) return new DiffSummary(0L, 0L, 0L, false);
        for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
            for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
                int x0 = Math.max(minX, cx << 4);
                int x1 = Math.min(maxX, (cx << 4) + 15);
                int z0 = Math.max(minZ, cz << 4);
                int z1 = Math.min(maxZ, (cz << 4) + 15);
                long columns = (long) (x1 - x0 + 1) * (z1 - z0 + 1);
                boolean loaded = a.isLoaded(x0, z0) && b.isLoaded(x0, z0);
                for (int sy = lowY >> 4; sy <= highY >> 4; sy++) {
                    int y0 = Math.max(lowY, sy << 4);
                    int y1 = Math.min(highY, (sy << 4) + 15);
                    long cells = columns * (y1 - y0 + 1);
                    if (!loaded) {
                        unloaded += cells;
                        continue;
                    }
                    if (a.airOnly(x0, y0, z0) && b.airOnly(x0, y0, z0)) {
                        compared += cells;
                        continue;
                    }
                    for (int y = y0; y <= y1; y++) {
                        for (int z = z0; z <= z1; z++) {
                            for (int x = x0; x <= x1; x++) {
                                int ia = a.stateIdAt(x, y, z);
                                int ib = b.stateIdAt(x, y, z);
                                if (ia == VoxelSource.NULL_STATE || ib == VoxelSource.NULL_STATE) {
                                    unloaded++;
                                    continue;
                                }
                                compared++;
                                if (ia == ib) continue;
                                if (airLike != null && airLike.test(ia) && airLike.test(ib)) continue;
                                different++;
                                if (visitor != null && !visitor.visit(x, y, z, ia, ib)) return new DiffSummary(compared, different, unloaded, true);
                            }
                        }
                    }
                }
            }
        }
        return new DiffSummary(compared, different, unloaded, false);
    }

    public static void scanFrom(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, StateTest test, long startIndex,
                                long maxReads, int maxMatches, StateVisitor visitor, ScanStep out) {
        if (source == null || test == null || out == null) throw new IllegalArgumentException("source, test and out must not be null");
        out.reset();
        int sizeX = maxX - minX + 1;
        int sizeZ = maxZ - minZ + 1;
        long layer = (long) sizeX * sizeZ;
        long volume = layer * (maxY - minY + 1);
        if (startIndex < 0L || startIndex > volume) throw new IllegalArgumentException("startIndex must be within 0.." + volume + " but was " + startIndex);
        long index = startIndex;
        long reads = 0L;
        int worldMin = source.minY();
        int worldMax = source.maxY();
        while (index < volume) {
            int y = minY + (int) (index / layer);
            long inLayer = index % layer;
            int z = minZ + (int) (inLayer / sizeX);
            int x = minX + (int) (inLayer % sizeX);
            if (y < worldMin || y >= worldMax) {
                index += layer - inLayer;
                continue;
            }
            int runEnd = Math.min(maxX, x | 15);
            int runLength = runEnd - x + 1;
            if (!source.isLoaded(x, z)) {
                out.unloadedCells += runLength;
                index += runLength;
                continue;
            }
            if (!source.mayContain(x, y, z, test)) {
                index += runLength;
                continue;
            }
            for (int cx = x; cx <= runEnd; cx++) {
                if (reads >= maxReads) {
                    out.next = index;
                    out.reads = (int) Math.min(reads, Integer.MAX_VALUE);
                    out.budgetReached = true;
                    return;
                }
                int id = source.stateIdAt(cx, y, z);
                reads++;
                index++;
                if (id == VoxelSource.NULL_STATE || !test.test(id)) continue;
                out.matches++;
                if (visitor != null && !visitor.visit(cx, y, z, id)) {
                    out.next = index;
                    out.reads = (int) Math.min(reads, Integer.MAX_VALUE);
                    out.stopped = true;
                    return;
                }
                if (out.matches >= maxMatches) {
                    out.next = index;
                    out.reads = (int) Math.min(reads, Integer.MAX_VALUE);
                    return;
                }
            }
        }
        out.next = volume;
        out.reads = (int) Math.min(reads, Integer.MAX_VALUE);
        out.exhausted = true;
    }

    public static void scanShape(VoxelSource source, ScanShape shape, StateTest test, StateVisitor visitor, ScanStep out) {
        if (source == null || shape == null || test == null || out == null) throw new IllegalArgumentException("source, shape, test and out must not be null");
        out.reset();
        int lowY = Math.max(shape.minY(), source.minY());
        int highY = Math.min(shape.maxY(), source.maxY() - 1);
        long reads = 0L;
        for (int y = lowY; y <= highY; y++) {
            for (int z = shape.minZ(); z <= shape.maxZ(); z++) {
                int lo = shape.rowMin(y, z);
                int hi = shape.rowMax(y, z);
                int x = lo;
                while (x <= hi) {
                    int runEnd = Math.min(hi, x | 15);
                    if (!source.isLoaded(x, z)) {
                        out.unloadedCells += runEnd - x + 1;
                        x = runEnd + 1;
                        continue;
                    }
                    if (!source.mayContain(x, y, z, test)) {
                        x = runEnd + 1;
                        continue;
                    }
                    for (int cx = x; cx <= runEnd; cx++) {
                        int id = source.stateIdAt(cx, y, z);
                        reads++;
                        if (id == VoxelSource.NULL_STATE || !test.test(id)) continue;
                        out.matches++;
                        if (visitor != null && !visitor.visit(cx, y, z, id)) {
                            out.stopped = true;
                            out.reads = (int) Math.min(reads, Integer.MAX_VALUE);
                            return;
                        }
                    }
                    x = runEnd + 1;
                }
            }
        }
        out.reads = (int) Math.min(reads, Integer.MAX_VALUE);
        out.exhausted = true;
    }

    public static WDCRegionPalette capture(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        if (source == null) throw new IllegalArgumentException("source must not be null");
        int sizeX = maxX - minX + 1;
        int sizeY = maxY - minY + 1;
        int sizeZ = maxZ - minZ + 1;
        WDCRegionPalette.Writer writer = new WDCRegionPalette.Writer(minX, minY, minZ, sizeX, sizeY, sizeZ);
        int worldMin = source.minY();
        int worldMax = source.maxY();
        int air = source.airStateId();
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                int rowBase = ((y - minY) * sizeZ + (z - minZ)) * sizeX;
                int x = minX;
                while (x <= maxX) {
                    int runEnd = Math.min(maxX, x | 15);
                    int from = rowBase + (x - minX);
                    int to = rowBase + (runEnd - minX) + 1;
                    if (y < worldMin || y >= worldMax || !source.isLoaded(x, z)) {
                        writer.fillUnloaded(from, to);
                    } else if (source.airOnly(x, y, z)) {
                        writer.fill(from, to, air);
                    } else {
                        for (int cx = x; cx <= runEnd; cx++) {
                            int id = source.stateIdAt(cx, y, z);
                            int slot = rowBase + (cx - minX);
                            if (id == VoxelSource.NULL_STATE) writer.setUnloaded(slot);
                            else writer.set(slot, id);
                        }
                    }
                    x = runEnd + 1;
                }
            }
        }
        return writer.finish();
    }
}

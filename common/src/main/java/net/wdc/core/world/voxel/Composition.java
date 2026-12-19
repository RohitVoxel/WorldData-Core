package net.wdc.core.world.voxel;

import net.wdc.core.api.spatial.WDCComposition;

public final class Composition {

    private Composition() {}

    public static void tally(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, WDCComposition out) {
        if (source == null || out == null) throw new IllegalArgumentException("source and out must not be null");
        out.reset();
        int lowY = Math.max(minY, source.minY());
        int highY = Math.min(maxY, source.maxY() - 1);
        IntCounts counts = new IntCounts();
        long total = 0L;
        int loaded = 0;
        int unloaded = 0;
        for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
            for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
                int x0 = Math.max(minX, cx << 4);
                int x1 = Math.min(maxX, (cx << 4) + 15);
                int z0 = Math.max(minZ, cz << 4);
                int z1 = Math.min(maxZ, (cz << 4) + 15);
                int columns = (x1 - x0 + 1) * (z1 - z0 + 1);
                if (!source.isLoaded(x0, z0)) {
                    unloaded += columns;
                    continue;
                }
                loaded += columns;
                if (lowY > highY) continue;
                for (int sy = lowY >> 4; sy <= highY >> 4; sy++) {
                    int y0 = Math.max(lowY, sy << 4);
                    int y1 = Math.min(highY, (sy << 4) + 15);
                    boolean whole = x0 == (cx << 4) && x1 == (cx << 4) + 15 && z0 == (cz << 4) && z1 == (cz << 4) + 15
                            && y0 == (sy << 4) && y1 == (sy << 4) + 15;
                    if (whole && source.tallySection(x0, y0, z0, counts)) {
                        total += 4096;
                        continue;
                    }
                    if (source.airOnly(x0, y0, z0)) {
                        counts.add(source.airStateId(), (x1 - x0 + 1) * (y1 - y0 + 1) * (z1 - z0 + 1));
                        total += (long) (x1 - x0 + 1) * (y1 - y0 + 1) * (z1 - z0 + 1);
                        continue;
                    }
                    for (int y = y0; y <= y1; y++) {
                        for (int z = z0; z <= z1; z++) {
                            for (int x = x0; x <= x1; x++) {
                                int id = source.stateIdAt(x, y, z);
                                if (id == VoxelSource.NULL_STATE) continue;
                                counts.increment(id);
                                total++;
                            }
                        }
                    }
                }
            }
        }
        int distinct = counts.size();
        out.stateIds = new int[distinct];
        out.counts = new int[distinct];
        counts.copyTo(out.stateIds, out.counts);
        out.distinct = distinct;
        out.total = total;
        out.loadedColumns = loaded;
        out.unloadedColumns = unloaded;
    }
}

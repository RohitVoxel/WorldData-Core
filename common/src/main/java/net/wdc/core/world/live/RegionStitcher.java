package net.wdc.core.world.live;

import net.wdc.core.api.snapshot.WDCChunkSnapshot;
import net.wdc.core.api.snapshot.WDCRegionSnapshot;
import net.wdc.core.debug.WDCMetrics;

public final class RegionStitcher {

    private RegionStitcher() {}

    public interface ChunkLookup {

        WDCChunkSnapshot snapshot(int chunkX, int chunkZ);
    }

    public static void checkRadius(int radius, int maxRadius) {
        if (radius < 0 || radius > maxRadius) {
            WDCMetrics.increment(WDCMetrics.Counter.SNAPSHOT_REGION_REJECTED);
            throw new IllegalArgumentException("region radius " + radius + " is outside 0.." + maxRadius
                    + " (maxRegionSnapshotRadius in worlddata_core.json)");
        }
    }

    public static WDCRegionSnapshot stitch(int centerChunkX, int centerChunkZ, int radius, int maxRadius, ChunkLookup lookup) {
        checkRadius(radius, maxRadius);
        int side = radius * 2 + 1;
        WDCChunkSnapshot[] chunks = new WDCChunkSnapshot[side * side];
        int index = 0;
        for (int dz = -radius; dz <= radius; dz++) {
            for (int dx = -radius; dx <= radius; dx++) {
                chunks[index++] = lookup.snapshot(centerChunkX + dx, centerChunkZ + dz);
            }
        }
        return new WDCRegionSnapshot(centerChunkX, centerChunkZ, radius, chunks);
    }
}

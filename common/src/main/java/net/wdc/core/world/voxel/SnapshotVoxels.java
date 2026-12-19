package net.wdc.core.world.voxel;

import net.wdc.core.api.snapshot.WDCChunkSnapshot;
import net.wdc.core.api.snapshot.WDCRegionSnapshot;
import net.wdc.core.world.storage.ColumnHeights;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;

public final class SnapshotVoxels implements VoxelSource {

    private static final int DEFAULT_MIN_Y = -64;
    private static final int DEFAULT_MAX_Y = 320;

    private final WDCRegionSnapshot region;
    private final GlobalBlockStateRegistry registry;
    private final int minY;
    private final int maxY;
    private final int airId;
    private int chunkX = Integer.MIN_VALUE;
    private int chunkZ = Integer.MIN_VALUE;
    private WDCChunkSnapshot chunk;
    private ColumnHeights heights;
    private WDCChunkSnapshot testChunk;
    private int testSection = Integer.MIN_VALUE;
    private Object testHandle;
    private boolean testResult;

    public SnapshotVoxels(WDCRegionSnapshot region, GlobalBlockStateRegistry registry) {
        if (region == null || registry == null) throw new IllegalArgumentException("region and registry must not be null");
        this.region = region;
        this.registry = registry;
        int lo = DEFAULT_MIN_Y;
        int hi = DEFAULT_MAX_Y;
        int air = registry.defaultAirId();
        outer:
        for (int cz = region.minChunkZ(); cz < region.minChunkZ() + region.side(); cz++) {
            for (int cx = region.minChunkX(); cx < region.minChunkX() + region.side(); cx++) {
                WDCChunkSnapshot candidate = region.chunk(cx, cz);
                if (candidate == null) continue;
                lo = candidate.minSectionY() << 4;
                hi = lo + (candidate.sectionCount() << 4);
                air = candidate.airStateId();
                break outer;
            }
        }
        this.minY = lo;
        this.maxY = hi;
        this.airId = air;
    }

    private WDCChunkSnapshot select(int x, int z) {
        int cx = x >> 4;
        int cz = z >> 4;
        if (cx != chunkX || cz != chunkZ) {
            chunkX = cx;
            chunkZ = cz;
            chunk = region.chunk(cx, cz);
            heights = null;
        }
        return chunk;
    }

    @Override
    public int minY() {
        return minY;
    }

    @Override
    public int maxY() {
        return maxY;
    }

    @Override
    public int airStateId() {
        return airId;
    }

    @Override
    public boolean isLoaded(int x, int z) {
        return select(x, z) != null;
    }

    @Override
    public int stateIdAt(int x, int y, int z) {
        WDCChunkSnapshot c = select(x, z);
        if (c == null || y < minY || y >= maxY) return NULL_STATE;
        return c.stateIdAtLocal(x & 15, y, z & 15);
    }

    @Override
    public int topY(int x, int z, int kind) {
        WDCChunkSnapshot c = select(x, z);
        if (c == null) return UNKNOWN_HEIGHT;
        ColumnHeights h = heights;
        if (h == null) {
            h = c.heightsOrCompute(registry);
            heights = h;
        }
        return h.get(kind, ((x & 15) << 4) | (z & 15));
    }

    @Override
    public boolean airOnly(int x, int y, int z) {
        WDCChunkSnapshot c = select(x, z);
        return c != null && y >= minY && y < maxY && !c.hasSection(y >> 4);
    }

    @Override
    public boolean mayContain(int x, int y, int z, StateTest test) {
        WDCChunkSnapshot c = select(x, z);
        if (c == null || y < minY || y >= maxY) return false;
        int section = y >> 4;
        Object handle = test.handle() != null ? test.handle() : test;
        if (c == testChunk && section == testSection && handle == testHandle) return testResult;
        boolean result = c.sectionMayMatch(section, test);
        testChunk = c;
        testSection = section;
        testHandle = handle;
        testResult = result;
        return result;
    }

    @Override
    public boolean tallySection(int x, int y, int z, TallySink sink) {
        WDCChunkSnapshot c = select(x, z);
        if (c == null || y < minY || y >= maxY) return false;
        return c.tallySection(y >> 4, sink);
    }
}

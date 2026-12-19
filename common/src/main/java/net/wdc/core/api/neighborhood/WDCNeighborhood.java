package net.wdc.core.api.neighborhood;

import net.wdc.core.api.request.WDCHeightKind;
import net.wdc.core.world.storage.ColumnHeights;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;

public final class WDCNeighborhood {

    public static final int SIDE = 3;
    public static final int SLOTS = 9;
    public static final int CENTER_SLOT = 4;
    public static final int NULL_STATE = GlobalBlockStateRegistry.NULL_ID;
    public static final int UNKNOWN_HEIGHT = ColumnHeights.UNKNOWN;
    public static final long UNLOADED_VERSION = -1L;

    public interface ChunkReader {

        int stateIdAt(int localX, int y, int localZ);

        int topY(int localX, int localZ, WDCHeightKind kind);

        long version();

        boolean isLoaded();
    }

    private final int centerChunkX;
    private final int centerChunkZ;
    private final ChunkReader[] readers;

    public WDCNeighborhood(int centerChunkX, int centerChunkZ, ChunkReader[] readers) {
        if (readers == null || readers.length != SLOTS) throw new IllegalArgumentException("a neighborhood has exactly " + SLOTS + " slots");
        this.centerChunkX = centerChunkX;
        this.centerChunkZ = centerChunkZ;
        this.readers = readers.clone();
    }

    public static int slotOf(int centerChunkX, int centerChunkZ, int chunkX, int chunkZ) {
        int dx = chunkX - centerChunkX + 1;
        int dz = chunkZ - centerChunkZ + 1;
        if ((dx | dz | (2 - dx) | (2 - dz)) < 0) return -1;
        return dz * SIDE + dx;
    }

    public int centerChunkX() {
        return centerChunkX;
    }

    public int centerChunkZ() {
        return centerChunkZ;
    }

    public boolean isLoaded(int dx, int dz) {
        ChunkReader reader = reader(dx, dz);
        return reader != null && reader.isLoaded();
    }

    public int loadedCount() {
        int count = 0;
        for (ChunkReader reader : readers) if (reader != null && reader.isLoaded()) count++;
        return count;
    }

    public long version(int dx, int dz) {
        ChunkReader reader = reader(dx, dz);
        return reader == null || !reader.isLoaded() ? UNLOADED_VERSION : reader.version();
    }

    public int stateIdAt(int blockX, int blockY, int blockZ) {
        int slot = slotOf(centerChunkX, centerChunkZ, blockX >> 4, blockZ >> 4);
        if (slot < 0) return NULL_STATE;
        ChunkReader reader = readers[slot];
        if (reader == null || !reader.isLoaded()) return NULL_STATE;
        return reader.stateIdAt(blockX & 15, blockY, blockZ & 15);
    }

    public int topY(int blockX, int blockZ, WDCHeightKind kind) {
        int slot = slotOf(centerChunkX, centerChunkZ, blockX >> 4, blockZ >> 4);
        if (slot < 0) return UNKNOWN_HEIGHT;
        ChunkReader reader = readers[slot];
        if (reader == null || !reader.isLoaded()) return UNKNOWN_HEIGHT;
        return reader.topY(blockX & 15, blockZ & 15, kind);
    }

    private ChunkReader reader(int dx, int dz) {
        if ((dx + 1 | dz + 1 | (1 - dx) | (1 - dz)) < 0) return null;
        return readers[(dz + 1) * SIDE + dx + 1];
    }
}

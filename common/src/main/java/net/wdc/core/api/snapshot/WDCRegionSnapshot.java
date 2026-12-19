package net.wdc.core.api.snapshot;

public final class WDCRegionSnapshot {

    private final int centerChunkX;
    private final int centerChunkZ;
    private final int radius;
    private final int side;
    private final WDCChunkSnapshot[] chunks;

    public WDCRegionSnapshot(int centerChunkX, int centerChunkZ, int radius, WDCChunkSnapshot[] chunks) {
        int side = radius * 2 + 1;
        if (radius < 0 || chunks == null || chunks.length != side * side) throw new IllegalArgumentException("chunks must hold " + side + "x" + side + " entries");
        this.centerChunkX = centerChunkX;
        this.centerChunkZ = centerChunkZ;
        this.radius = radius;
        this.side = side;
        this.chunks = chunks.clone();
    }

    public int centerChunkX() {
        return centerChunkX;
    }

    public int centerChunkZ() {
        return centerChunkZ;
    }

    public int radius() {
        return radius;
    }

    public int side() {
        return side;
    }

    public int minChunkX() {
        return centerChunkX - radius;
    }

    public int minChunkZ() {
        return centerChunkZ - radius;
    }

    public boolean contains(int chunkX, int chunkZ) {
        int dx = chunkX - minChunkX();
        int dz = chunkZ - minChunkZ();
        return (dx | dz | (side - 1 - dx) | (side - 1 - dz)) >= 0;
    }

    public WDCChunkSnapshot chunk(int chunkX, int chunkZ) {
        if (!contains(chunkX, chunkZ)) return null;
        return chunks[(chunkZ - minChunkZ()) * side + (chunkX - minChunkX())];
    }

    public int loadedCount() {
        int count = 0;
        for (WDCChunkSnapshot chunk : chunks) if (chunk != null) count++;
        return count;
    }

    public int stateIdAt(int blockX, int blockY, int blockZ) {
        WDCChunkSnapshot chunk = chunk(blockX >> 4, blockZ >> 4);
        return chunk == null ? WDCChunkSnapshot.NULL_STATE : chunk.stateIdAt(blockX, blockY, blockZ);
    }
}

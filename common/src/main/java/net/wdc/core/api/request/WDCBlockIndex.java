package net.wdc.core.api.request;

import net.wdc.core.world.storage.GlobalBlockStateRegistry;

public final class WDCBlockIndex {

    private final WDCChunkResult result;

    WDCBlockIndex(WDCChunkResult result) {
        if (result == null) throw new IllegalArgumentException("result must not be null");
        this.result = result;
    }

    public int stateIdAt(int localX, int localZ, int blockY) {
        return result.stateIdAt((result.chunkX() << 4) | (localX & 15), blockY, (result.chunkZ() << 4) | (localZ & 15));
    }

    public WDCMaterial materialAt(int localX, int localZ, int blockY) {
        return result.materialAt((result.chunkX() << 4) | (localX & 15), blockY, (result.chunkZ() << 4) | (localZ & 15));
    }

    public boolean isPresent(int localX, int localZ, int blockY) {
        return stateIdAt(localX, localZ, blockY) != GlobalBlockStateRegistry.NULL_ID;
    }

    public WDCBlockInfo blockAt(int localX, int localZ, int blockY) {
        return result.blockAt((result.chunkX() << 4) | (localX & 15), blockY, (result.chunkZ() << 4) | (localZ & 15));
    }
}

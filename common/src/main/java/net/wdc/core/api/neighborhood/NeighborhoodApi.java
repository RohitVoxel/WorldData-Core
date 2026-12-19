package net.wdc.core.api.neighborhood;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.wdc.core.api.request.WDCHeightKind;
import net.wdc.core.debug.WDCOps;
import net.wdc.core.world.live.LiveHeights;
import net.wdc.core.world.live.LiveLevels;
import net.wdc.core.world.live.LiveScan;
import net.wdc.core.world.live.LiveTopology;
import net.wdc.core.world.live.WDCChunkAttachment;

public final class NeighborhoodApi {

    private static final String OPERATION = "neighborhood reads";

    @FunctionalInterface
    private interface ChunkLookup {
        LevelChunk chunkAt(int chunkX, int chunkZ);
    }

    public WDCNeighborhood around(Level level, int centerChunkX, int centerChunkZ) {
        WDCOps.query();
        LiveLevels.requireOwningThread(level, OPERATION);
        return resolve(centerChunkX, centerChunkZ, (cx, cz) -> LiveLevels.chunkNow(level, cx, cz));
    }

    public WDCNeighborhood around(String dimensionId, int centerChunkX, int centerChunkZ) {
        WDCOps.query();
        return resolve(centerChunkX, centerChunkZ, (cx, cz) -> LiveLevels.loadedChunk(OPERATION, dimensionId, cx, cz));
    }

    private static WDCNeighborhood resolve(int centerChunkX, int centerChunkZ, ChunkLookup lookup) {
        LevelChunk center = lookup.chunkAt(centerChunkX, centerChunkZ);
        WDCChunkAttachment owner = center == null ? null : LiveLevels.attachmentOf(center);
        int epoch = LiveTopology.epoch();
        if (owner != null && !owner.unloaded) {
            WDCNeighborhood cached = owner.neighborhood;
            if (cached != null && owner.neighborhoodEpoch == epoch) return cached;
        }
        WDCNeighborhood.ChunkReader[] readers = new WDCNeighborhood.ChunkReader[WDCNeighborhood.SLOTS];
        boolean complete = center != null;
        int slot = 0;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                LevelChunk chunk = dx == 0 && dz == 0 ? center : lookup.chunkAt(centerChunkX + dx, centerChunkZ + dz);
                WDCNeighborhood.ChunkReader reader = readerOf(chunk);
                if (reader == null) complete = false;
                readers[slot++] = reader;
            }
        }
        WDCNeighborhood built = new WDCNeighborhood(centerChunkX, centerChunkZ, readers);
        if (complete && owner != null && !owner.unloaded) {
            owner.neighborhood = built;
            owner.neighborhoodEpoch = epoch;
        }
        return built;
    }

    private static WDCNeighborhood.ChunkReader readerOf(LevelChunk chunk) {
        if (chunk == null) return null;
        WDCChunkAttachment owner = LiveLevels.attachmentOf(chunk);
        if (owner == null) return null;
        Object cached = owner.liveReader;
        if (cached instanceof LiveChunkReader reader) return reader;
        LiveChunkReader reader = new LiveChunkReader(owner);
        owner.liveReader = reader;
        return reader;
    }

    private static final class LiveChunkReader implements WDCNeighborhood.ChunkReader {

        private final WDCChunkAttachment owner;

        LiveChunkReader(WDCChunkAttachment owner) {
            this.owner = owner;
        }

        @Override
        public boolean isLoaded() {
            return !owner.unloaded;
        }

        @Override
        public long version() {
            return owner.versionOrUnloaded();
        }

        @Override
        public int stateIdAt(int localX, int y, int localZ) {
            if (owner.unloaded) return WDCNeighborhood.NULL_STATE;
            LevelChunkSection[] sections = owner.sections;
            if (sections == null) return WDCNeighborhood.NULL_STATE;
            int slot = (y >> 4) - owner.minSectionY;
            if (slot < 0 || slot >= sections.length) return WDCNeighborhood.NULL_STATE;
            LevelChunkSection section = sections[slot];
            if (section == null) return WDCNeighborhood.NULL_STATE;
            return LiveScan.idAtIndex(section, ((y & 15) << 8) | (localZ << 4) | localX);
        }

        @Override
        public int topY(int localX, int localZ, WDCHeightKind kind) {
            if (owner.unloaded) return WDCNeighborhood.UNKNOWN_HEIGHT;
            return LiveHeights.topY(owner, kind.kindIndex(), localX, localZ);
        }
    }
}

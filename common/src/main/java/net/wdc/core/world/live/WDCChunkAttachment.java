package net.wdc.core.world.live;

import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.wdc.core.world.section.ChunkSummary;
import net.wdc.core.api.neighborhood.WDCNeighborhood;
import net.wdc.core.api.snapshot.WDCChunkSnapshot;
import net.wdc.core.world.storage.ColumnHeights;

import java.lang.ref.SoftReference;
import java.util.concurrent.atomic.AtomicLongFieldUpdater;
import java.util.function.LongSupplier;

public final class WDCChunkAttachment {

    public static final long UNLOADED_VERSION = -1L;

    private static final AtomicLongFieldUpdater<WDCChunkAttachment> VERSION =
            AtomicLongFieldUpdater.newUpdater(WDCChunkAttachment.class, "chunkVersion");

    public final int chunkX;
    public final int chunkZ;
    public final int minSectionY;
    public final int sectionCount;
    public volatile long chunkVersion = 1L;
    public long lastModifiedGameTime;
    public volatile boolean unloaded;
    public boolean serverSide = true;
    public ColumnHeights columnHeights;
    public boolean heightsDirty;
    public volatile SoftReference<WDCChunkSnapshot> cachedSnapshot;
    public long cachedSnapshotVersion;
    public Object blockIndex;
    public LevelChunkSection[] sections;
    public LevelChunk chunk;
    public ChunkSummary chunkSummary;
    public Object resultView;
    public Object liveReader;
    public WDCNeighborhood neighborhood;
    public int neighborhoodEpoch = -1;
    long heightsStructureTick = Long.MIN_VALUE;
    long integrityTick = Long.MIN_VALUE;
    volatile LiveTracker.Ref tracker;

    private final LongSupplier clock;

    public WDCChunkAttachment(int chunkX, int chunkZ, int minSectionY, int sectionCount, LongSupplier clock) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.minSectionY = minSectionY;
        this.sectionCount = sectionCount;
        this.clock = clock == null ? () -> 0L : clock;
    }

    public long bump() {
        lastModifiedGameTime = clock.getAsLong();
        return VERSION.incrementAndGet(this);
    }

    public long now() {
        return clock.getAsLong();
    }

    public void markHeightsDirty() {
        if (columnHeights != null) heightsDirty = true;
    }

    public void release() {
        columnHeights = null;
        heightsDirty = false;
        cachedSnapshot = null;
        cachedSnapshotVersion = 0L;
        blockIndex = null;
        sections = null;
        chunk = null;
        chunkSummary = null;
        resultView = null;
        liveReader = null;
        neighborhood = null;
        neighborhoodEpoch = -1;
        heightsStructureTick = Long.MIN_VALUE;
        integrityTick = Long.MIN_VALUE;
    }

    public long versionOrUnloaded() {
        return unloaded ? UNLOADED_VERSION : chunkVersion;
    }
}

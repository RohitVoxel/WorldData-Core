package net.wdc.core.api.versions;

import net.wdc.core.debug.WDCOps;
import net.wdc.core.world.live.LiveLevels;
import net.wdc.core.world.live.LiveVersions;
import net.wdc.core.world.live.WDCChunkAttachment;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.function.IntConsumer;

public final class VersionsApi {

    public static final long UNLOADED_VERSION = WDCChunkAttachment.UNLOADED_VERSION;
    public static final long UNKNOWN = UNLOADED_VERSION;

    private static final String OPERATION = "version reads";
    private static final long SEED = 1125899906842597L;
    private static final ThreadLocal<long[]> MASK = ThreadLocal.withInitial(() -> new long[1]);

    public long chunkVersion(Level level, int chunkX, int chunkZ) {
        WDCOps.query();
        LiveLevels.requireOwningThread(level, OPERATION);
        LevelChunk chunk = LiveLevels.chunkNow(level, chunkX, chunkZ);
        return chunk == null ? UNKNOWN : LiveVersions.chunkVersion(chunk);
    }

    public long sectionVersion(Level level, int chunkX, int sectionY, int chunkZ) {
        WDCOps.query();
        LiveLevels.requireOwningThread(level, OPERATION);
        LevelChunk chunk = LiveLevels.chunkNow(level, chunkX, chunkZ);
        return chunk == null ? UNKNOWN : LiveVersions.sectionVersion(chunk, sectionY);
    }

    public long chunkVersion(String dimensionId, int chunkX, int chunkZ) {
        WDCOps.query();
        LevelChunk chunk = LiveLevels.loadedChunk(OPERATION, dimensionId, chunkX, chunkZ);
        return chunk == null ? UNKNOWN : LiveVersions.chunkVersion(chunk);
    }

    public long sectionVersion(String dimensionId, int chunkX, int sectionY, int chunkZ) {
        WDCOps.query();
        LevelChunk chunk = LiveLevels.loadedChunk(OPERATION, dimensionId, chunkX, chunkZ);
        return chunk == null ? UNKNOWN : LiveVersions.sectionVersion(chunk, sectionY);
    }

    public boolean invalidateSection(Level level, int chunkX, int sectionY, int chunkZ) {
        WDCOps.query();
        LiveLevels.requireOwningThread(level, OPERATION);
        LevelChunk chunk = LiveLevels.chunkNow(level, chunkX, chunkZ);
        return chunk != null && LiveVersions.invalidateSection(chunk, sectionY);
    }

    public boolean invalidateChunk(Level level, int chunkX, int chunkZ) {
        WDCOps.query();
        LiveLevels.requireOwningThread(level, OPERATION);
        LevelChunk chunk = LiveLevels.chunkNow(level, chunkX, chunkZ);
        return chunk != null && LiveVersions.invalidateChunk(chunk);
    }

    public boolean hasChunkChangedSince(Level level, int chunkX, int chunkZ, long lastSeenVersion) {
        return chunkVersion(level, chunkX, chunkZ) != lastSeenVersion;
    }

    public boolean hasSectionChanged(Level level, int x, int y, int z, long lastSectionVersion) {
        return sectionVersion(level, x >> 4, y >> 4, z >> 4) != lastSectionVersion;
    }

    public long regionHash(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        requireBox(minX, minY, minZ, maxX, maxY, maxZ);
        WDCOps.query();
        LiveLevels.requireOwningThread(level, OPERATION);
        long hash = SEED;
        for (int chunkZ = minZ >> 4; chunkZ <= maxZ >> 4; chunkZ++) {
            for (int chunkX = minX >> 4; chunkX <= maxX >> 4; chunkX++) {
                LevelChunk chunk = LiveLevels.chunkNow(level, chunkX, chunkZ);
                for (int sectionY = minY >> 4; sectionY <= maxY >> 4; sectionY++) {
                    long version = chunk == null ? UNKNOWN : LiveVersions.sectionVersion(chunk, sectionY);
                    hash = 31L * hash + version;
                }
                hash = 31L * hash + (chunk == null ? UNKNOWN : LiveVersions.chunkVersion(chunk));
            }
        }
        return hash;
    }

    public boolean hasBoxChangedSince(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, long[] lastVersions) {
        requireBox(minX, minY, minZ, maxX, maxY, maxZ);
        if (lastVersions == null) throw new IllegalArgumentException("lastVersions must not be null");
        int needed = ((maxX >> 4) - (minX >> 4) + 1) * ((maxZ >> 4) - (minZ >> 4) + 1) * ((maxY >> 4) - (minY >> 4) + 1);
        if (lastVersions.length < needed) {
            throw new IllegalArgumentException("lastVersions must hold at least " + needed + " entries but has " + lastVersions.length);
        }
        WDCOps.query();
        LiveLevels.requireOwningThread(level, OPERATION);
        boolean changed = false;
        int index = 0;
        for (int chunkZ = minZ >> 4; chunkZ <= maxZ >> 4; chunkZ++) {
            for (int chunkX = minX >> 4; chunkX <= maxX >> 4; chunkX++) {
                LevelChunk chunk = LiveLevels.chunkNow(level, chunkX, chunkZ);
                for (int sectionY = minY >> 4; sectionY <= maxY >> 4; sectionY++) {
                    long version = chunk == null ? UNKNOWN : LiveVersions.sectionVersion(chunk, sectionY);
                    if (lastVersions[index] != version) {
                        changed = true;
                        lastVersions[index] = version;
                    }
                    index++;
                }
            }
        }
        return changed;
    }

    public int collectChangedInBox(Level level, int minChunkX, int minChunkZ, int maxChunkX, int maxChunkZ, long[] knownVersions,
                                   IntConsumer changedConsumer) {
        if (minChunkX > maxChunkX || minChunkZ > maxChunkZ) throw new IllegalArgumentException("min must not exceed max");
        if (knownVersions == null || changedConsumer == null) throw new IllegalArgumentException("knownVersions and changedConsumer must not be null");
        int width = maxChunkX - minChunkX + 1;
        long total = (long) width * (maxChunkZ - minChunkZ + 1);
        if (knownVersions.length < total) {
            throw new IllegalArgumentException("knownVersions must hold at least " + total + " entries but has " + knownVersions.length);
        }
        WDCOps.query();
        LiveLevels.requireOwningThread(level, OPERATION);
        int changed = 0;
        for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
            for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
                int index = (chunkZ - minChunkZ) * width + (chunkX - minChunkX);
                LevelChunk chunk = LiveLevels.chunkNow(level, chunkX, chunkZ);
                long version = chunk == null ? UNKNOWN : LiveVersions.chunkVersion(chunk);
                if (knownVersions[index] == version) continue;
                knownVersions[index] = version;
                changed++;
                changedConsumer.accept(index);
            }
        }
        return changed;
    }

    public long neighborVersionStamp(Level level, int x, int y, int z) {
        WDCOps.query();
        LiveLevels.requireOwningThread(level, OPERATION);
        return LiveVersions.neighbourStamp(level, x, y, z);
    }

    public long changedSectionMask(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, long[] lastVersions) {
        requireBox(minX, minY, minZ, maxX, maxY, maxZ);
        if (lastVersions == null) throw new IllegalArgumentException("lastVersions must not be null");
        long sections = (long) ((maxX >> 4) - (minX >> 4) + 1) * ((maxZ >> 4) - (minZ >> 4) + 1) * ((maxY >> 4) - (minY >> 4) + 1);
        if (sections > 64) {
            throw new IllegalArgumentException("the box covers " + sections + " sections but a mask holds at most 64; use hasBoxChangedSince for larger boxes");
        }
        if (lastVersions.length < sections) {
            throw new IllegalArgumentException("lastVersions must hold at least " + sections + " entries but has " + lastVersions.length);
        }
        WDCOps.query();
        LiveLevels.requireOwningThread(level, OPERATION);
        long[] mask = MASK.get();
        LiveVersions.refreshSections(level, minX, minY, minZ, maxX, maxY, maxZ, lastVersions, mask);
        return mask[0];
    }

    public int levelUnloadEpoch() {
        return LiveVersions.levelUnloadEpoch();
    }

    private static void requireBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        if (minX > maxX || minY > maxY || minZ > maxZ) throw new IllegalArgumentException("min must not exceed max");
    }
}

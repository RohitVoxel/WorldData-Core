package net.wdc.core.world.live;

import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.wdc.core.world.section.IntegrityPolicy;

public final class LiveVersions {

    public static final long UNKNOWN = -1L;

    private static volatile int globalLevelUnloadEpoch;

    private LiveVersions() {}

    public static int levelUnloadEpoch() {
        return globalLevelUnloadEpoch;
    }

    public static void bumpLevelUnloadEpoch() {
        globalLevelUnloadEpoch++;
    }

    public static long chunkVersion(LevelChunk chunk) {
        WDCChunkAttachment attachment = LiveLevels.attachmentOf(chunk);
        if (attachment == null) return UNKNOWN;
        verifyIntegrity(attachment, chunk);
        return attachment.versionOrUnloaded();
    }

    private static void verifyIntegrity(WDCChunkAttachment owner, LevelChunk chunk) {
        if (!IntegrityPolicy.detectSilentRawWordEdits() || owner.unloaded) return;
        long now = owner.now();
        if (owner.integrityTick == now) return;
        owner.integrityTick = now;
        for (LevelChunkSection section : chunk.getSections()) {
            WDCSectionAttachment attachment = LiveSection.boundAttachment(section);
            if (attachment != null) LiveSection.verifyIntegrity(section, attachment);
        }
    }

    public static boolean invalidateSection(LevelChunk chunk, int sectionY) {
        WDCChunkAttachment owner = LiveLevels.attachmentOf(chunk);
        if (owner == null || owner.unloaded) return false;
        int slot = sectionY - owner.minSectionY;
        LevelChunkSection[] sections = chunk.getSections();
        if (slot < 0 || slot >= sections.length) return false;
        WDCSectionAttachment attachment = LiveSection.boundAttachment(sections[slot]);
        if (attachment == null) return false;
        LiveSection.invalidate(attachment);
        return true;
    }

    public static boolean invalidateChunk(LevelChunk chunk) {
        WDCChunkAttachment owner = LiveLevels.attachmentOf(chunk);
        if (owner == null || owner.unloaded) return false;
        for (LevelChunkSection section : chunk.getSections()) {
            WDCSectionAttachment attachment = LiveSection.boundAttachment(section);
            if (attachment != null) LiveSection.invalidate(attachment);
        }
        owner.bump();
        owner.markHeightsDirty();
        return true;
    }

    public static long sectionVersion(LevelChunk chunk, int sectionY) {
        WDCChunkAttachment owner = LiveLevels.attachmentOf(chunk);
        if (owner == null || owner.unloaded) return UNKNOWN;
        verifyIntegrity(owner, chunk);
        int slot = sectionY - owner.minSectionY;
        LevelChunkSection[] sections = chunk.getSections();
        if (slot < 0 || slot >= sections.length) return UNKNOWN;
        if (!(sections[slot] instanceof WDCSectionHolder holder)) return UNKNOWN;
        WDCSectionAttachment attachment = holder.wdc$attachment();
        return attachment == null ? UNKNOWN : attachment.sectionVersion;
    }

    public static int refreshSections(net.minecraft.world.level.Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, long[] last, long[] maskOut) {
        int cx0 = minX >> 4;
        int cx1 = maxX >> 4;
        int cz0 = minZ >> 4;
        int cz1 = maxZ >> 4;
        int sy0 = minY >> 4;
        int sy1 = maxY >> 4;
        int height = sy1 - sy0 + 1;
        int width = cx1 - cx0 + 1;
        int changed = 0;
        long mask = 0L;
        for (int cz = cz0; cz <= cz1; cz++) {
            for (int cx = cx0; cx <= cx1; cx++) {
                LevelChunk chunk = LiveLevels.chunkNow(level, cx, cz);
                int base = ((cz - cz0) * width + (cx - cx0)) * height;
                for (int sy = sy0; sy <= sy1; sy++) {
                    long version = chunk == null ? UNKNOWN : sectionVersion(chunk, sy);
                    int index = base + sy - sy0;
                    if (last[index] != version) {
                        last[index] = version;
                        changed++;
                        if (index < 64) mask |= 1L << index;
                    }
                }
            }
        }
        if (maskOut != null) maskOut[0] = mask;
        return changed;
    }

    public static long neighbourStamp(net.minecraft.world.level.Level level, int x, int y, int z) {
        int cx = x >> 4;
        int cz = z >> 4;
        int sy = y >> 4;
        long hash = 1125899906842597L;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                LevelChunk chunk = LiveLevels.chunkNow(level, cx + dx, cz + dz);
                for (int dy = -1; dy <= 1; dy++) {
                    long version = chunk == null ? UNKNOWN : sectionVersion(chunk, sy + dy);
                    hash = 31L * hash + version;
                }
            }
        }
        return hash;
    }
}

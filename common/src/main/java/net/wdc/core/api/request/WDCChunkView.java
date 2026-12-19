package net.wdc.core.api.request;

import net.wdc.core.world.live.LiveVersions;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

public final class WDCChunkView {

    private final LevelChunk chunk;

    WDCChunkView(LevelChunk chunk) {
        this.chunk = chunk;
    }

    public int chunkX() {
        return chunk.getPos().x;
    }

    public int chunkZ() {
        return chunk.getPos().z;
    }

    public long version() {
        return LiveVersions.chunkVersion(chunk);
    }

    public int sectionCount() {
        return chunk.getSections().length;
    }

    public int minSectionY() {
        return chunk.getMinSection();
    }

    public boolean hasSection(int sectionY) {
        int slot = sectionY - chunk.getMinSection();
        return slot >= 0 && slot < chunk.getSections().length;
    }

    public WDCSectionView getSection(int sectionY) {
        int slot = sectionY - chunk.getMinSection();
        LevelChunkSection[] sections = chunk.getSections();
        if (slot < 0 || slot >= sections.length) return null;
        return new WDCSectionView(sections[slot], sectionY);
    }
}

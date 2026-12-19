package net.wdc.core.api.request;

import net.wdc.core.world.live.LiveScan;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

public final class WDCSectionOccupancy {

    private final LevelChunk chunk;

    WDCSectionOccupancy(LevelChunk chunk) {
        if (chunk == null) throw new IllegalArgumentException("chunk must not be null");
        this.chunk = chunk;
    }

    private LevelChunkSection sectionAt(int sectionY) {
        int slot = sectionY - chunk.getMinSection();
        LevelChunkSection[] sections = chunk.getSections();
        return slot < 0 || slot >= sections.length ? null : sections[slot];
    }

    public boolean contains(int sectionY, WDCMaterial material) {
        LevelChunkSection section = sectionAt(sectionY);
        return section != null && LiveScan.has(section, BlockMatcher.ofMaterial(material));
    }

    public int countOf(int sectionY, WDCMaterial material) {
        LevelChunkSection section = sectionAt(sectionY);
        return section == null ? 0 : LiveScan.count(section, BlockMatcher.ofMaterial(material));
    }

    public boolean isEmpty(int sectionY) {
        LevelChunkSection section = sectionAt(sectionY);
        return section == null || section.hasOnlyAir();
    }
}

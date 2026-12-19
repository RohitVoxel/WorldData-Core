package net.wdc.core.api.request;

import net.wdc.core.world.live.LiveScan;
import net.wdc.core.world.live.WDCSectionAttachment;
import net.wdc.core.world.live.WDCSectionHolder;
import net.minecraft.world.level.chunk.LevelChunkSection;

public final class WDCSectionView {

    private final LevelChunkSection section;
    private final int sectionY;

    WDCSectionView(LevelChunkSection section, int sectionY) {
        this.section = section;
        this.sectionY = sectionY;
    }

    public int sectionY() {
        return sectionY;
    }

    public boolean isEmpty() {
        return section.hasOnlyAir();
    }

    public long version() {
        if (!(section instanceof WDCSectionHolder holder)) return -1L;
        WDCSectionAttachment attachment = holder.wdc$attachment();
        return attachment == null ? -1L : attachment.sectionVersion;
    }

    public int getBlock(int localX, int localY, int localZ) {
        return LiveScan.stateIdAt(section, localX & 15, localY & 15, localZ & 15);
    }

    public int count(BlockMatcher matcher) {
        return LiveScan.count(section, matcher);
    }

    public boolean has(BlockMatcher matcher) {
        return LiveScan.has(section, matcher);
    }
}

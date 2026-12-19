package net.wdc.core.api.terrain;

import net.wdc.core.api.request.BlockMatcher;

public final class SafeSpotOptions {

    public int height = 2;
    public int verticalRange = 16;
    public BlockMatcher extraHazards;

    public static SafeSpotOptions defaults() {
        return new SafeSpotOptions();
    }

    public SafeSpotOptions height(int cells) {
        this.height = cells;
        return this;
    }

    public SafeSpotOptions verticalRange(int cells) {
        this.verticalRange = cells;
        return this;
    }

    public SafeSpotOptions hazards(BlockMatcher extra) {
        this.extraHazards = extra;
        return this;
    }
}

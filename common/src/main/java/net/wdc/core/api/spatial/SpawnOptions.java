package net.wdc.core.api.spatial;

import net.wdc.core.api.request.BlockMatcher;

public final class SpawnOptions {

    public int headroom = 2;
    public int maxBlockLight = -1;
    public int maxSkyLight = -1;
    public int minY = Integer.MIN_VALUE;
    public int maxY = Integer.MAX_VALUE;
    public BlockMatcher requiredFloor;
    public BlockMatcher forbiddenFloor;
    public BlockMatcher extraHazards;

    public static SpawnOptions defaults() {
        return new SpawnOptions();
    }

    public SpawnOptions headroom(int cells) {
        this.headroom = cells;
        return this;
    }

    public SpawnOptions lightAtMost(int blockLight, int skyLight) {
        this.maxBlockLight = blockLight;
        this.maxSkyLight = skyLight;
        return this;
    }

    public SpawnOptions yRange(int minY, int maxY) {
        this.minY = minY;
        this.maxY = maxY;
        return this;
    }

    public SpawnOptions floor(BlockMatcher required, BlockMatcher forbidden) {
        this.requiredFloor = required;
        this.forbiddenFloor = forbidden;
        return this;
    }

    public SpawnOptions hazards(BlockMatcher extra) {
        this.extraHazards = extra;
        return this;
    }
}

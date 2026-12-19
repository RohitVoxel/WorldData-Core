package net.wdc.core.api.request;

import net.wdc.core.world.storage.ColumnHeights;

public enum WDCHeightKind {
    WORLD_SURFACE(ColumnHeights.KIND_SURFACE),
    OCEAN_FLOOR(ColumnHeights.KIND_FLOOR),
    MOTION_BLOCKING(ColumnHeights.KIND_MOTION),
    MOTION_BLOCKING_NO_LEAVES(ColumnHeights.KIND_NO_LEAVES);

    private final int kindIndex;

    WDCHeightKind(int kindIndex) {
        this.kindIndex = kindIndex;
    }

    public int kindIndex() {
        return kindIndex;
    }
}

package net.wdc.core.api.request;

import net.wdc.core.world.storage.ColumnHeights;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;

public final class WDCColumn {

    public static final int UNKNOWN = ColumnHeights.UNKNOWN;

    private final ColumnHeights heights;

    public static WDCColumn of(ColumnHeights heights, GlobalBlockStateRegistry registry) {
        return new WDCColumn(heights, registry);
    }

    WDCColumn(ColumnHeights heights, GlobalBlockStateRegistry registry) {
        if (heights == null) throw new IllegalArgumentException("heights must not be null");
        this.heights = heights;
    }

    boolean sharesHeights(ColumnHeights other) {
        return heights == other;
    }

    public ColumnHeights heightsTable() {
        return heights;
    }

    public int topSolidY(int localX, int localZ) {
        return heights.get(ColumnHeights.KIND_SOLID, (localX << 4) | localZ);
    }

    public int topWaterY(int localX, int localZ) {
        return heights.get(ColumnHeights.KIND_WATER, (localX << 4) | localZ);
    }

    public boolean isWaterColumn(int localX, int localZ) {
        return topWaterY(localX, localZ) != UNKNOWN;
    }

    public WDCMaterial surfaceMaterial(int localX, int localZ) {
        return WDCMaterial.UNKNOWN;
    }
}

package net.wdc.core.world.live;

import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.world.storage.ColumnHeights;
import net.wdc.core.world.storage.ColumnSource;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;

import java.util.function.Supplier;

public final class HeightsMaintenance {

    private HeightsMaintenance() {}

    public static boolean isActive(WDCChunkAttachment owner) {
        return owner != null && owner.columnHeights != null && !owner.heightsDirty;
    }

    public static ColumnHeights ensure(WDCChunkAttachment owner, GlobalBlockStateRegistry registry, Supplier<ColumnSource> source) {
        if (owner == null || owner.unloaded) return null;
        ColumnHeights heights = owner.columnHeights;
        if (heights != null && !owner.heightsDirty && heights.matches(registry)) return heights;
        heights = ColumnHeights.build(source.get(), registry);
        owner.columnHeights = heights;
        owner.heightsDirty = false;
        WDCMetrics.increment(WDCMetrics.Counter.HEIGHTS_BUILT);
        return heights;
    }

    public static boolean apply(WDCChunkAttachment owner, ColumnSource source, GlobalBlockStateRegistry registry,
                                int localX, int y, int localZ, int oldClass, int newClass) {
        if (!isActive(owner)) return false;
        ColumnHeights heights = owner.columnHeights;
        if (!heights.matches(registry)) {
            owner.heightsDirty = true;
            return false;
        }
        heights.update(source, localX, y, localZ, oldClass, newClass);
        WDCMetrics.increment(WDCMetrics.Counter.HEIGHTS_INCREMENTAL);
        return true;
    }
}

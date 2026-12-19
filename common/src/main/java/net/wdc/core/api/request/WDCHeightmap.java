package net.wdc.core.api.request;

import net.wdc.core.world.live.LiveHeights;
import net.wdc.core.world.live.WDCChunkAttachment;
import net.wdc.core.world.storage.ColumnHeights;

public final class WDCHeightmap {

    public static final int UNKNOWN = ColumnHeights.UNKNOWN;

    private final ColumnHeights heights;
    private final WDCChunkAttachment live;

    public static WDCHeightmap of(ColumnHeights heights) {
        return new WDCHeightmap(heights);
    }

    WDCHeightmap(ColumnHeights heights) {
        if (heights == null) throw new IllegalArgumentException("heights must not be null");
        this.heights = heights;
        this.live = null;
    }

    WDCHeightmap(WDCChunkAttachment live) {
        if (live == null) throw new IllegalArgumentException("live must not be null");
        this.heights = null;
        this.live = live;
    }

    boolean boundTo(WDCChunkAttachment owner) {
        return live == owner;
    }

    public int topY(int localX, int localZ) {
        return topY(localX, localZ, WDCHeightKind.WORLD_SURFACE);
    }

    public int topY(int localX, int localZ, WDCHeightKind kind) {
        if (kind == null) throw new IllegalArgumentException("kind must not be null");
        WDCChunkAttachment owner = live;
        if (owner != null) return LiveHeights.topY(owner, kind.kindIndex(), localX, localZ);
        return heights.get(kind.kindIndex(), (localX << 4) | localZ);
    }
}

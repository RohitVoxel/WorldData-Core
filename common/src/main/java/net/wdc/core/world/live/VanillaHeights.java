package net.wdc.core.world.live;

import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.wdc.core.world.storage.ColumnHeights;

final class VanillaHeights {

    private static final Heightmap.Types[] TYPES = new Heightmap.Types[ColumnHeights.KIND_COUNT];

    static {
        TYPES[ColumnHeights.KIND_SURFACE] = Heightmap.Types.WORLD_SURFACE;
        TYPES[ColumnHeights.KIND_FLOOR] = Heightmap.Types.OCEAN_FLOOR;
        TYPES[ColumnHeights.KIND_NO_LEAVES] = Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
        TYPES[ColumnHeights.KIND_MOTION] = Heightmap.Types.MOTION_BLOCKING;
    }

    private VanillaHeights() {}

    static boolean serves(WDCChunkAttachment owner, int kind) {
        if (kind < 0 || kind >= TYPES.length || TYPES[kind] == null || owner.chunk == null) return false;
        return owner.serverSide || kind == ColumnHeights.KIND_SURFACE || kind == ColumnHeights.KIND_MOTION;
    }

    static int read(LevelChunk chunk, int kind, int localX, int localZ) {
        int top = chunk.getHeight(TYPES[kind], localX, localZ);
        return top < chunk.getMinBuildHeight() ? ColumnHeights.UNKNOWN : top;
    }
}

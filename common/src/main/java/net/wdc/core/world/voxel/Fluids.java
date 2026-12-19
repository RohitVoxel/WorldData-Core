package net.wdc.core.world.voxel;

import net.wdc.core.api.spatial.FloodResult;
import net.wdc.core.api.spatial.FluidCounts;
import net.wdc.core.api.spatial.PoolMetrics;
import net.wdc.core.world.material.WDCFluidInfo;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;
import net.wdc.core.api.spatial.WDCComposition;
import net.wdc.core.api.spatial.WaterColumn;
import net.wdc.core.world.storage.ColumnHeights;

import java.util.function.IntUnaryOperator;

public final class Fluids {

    private Fluids() {}

    public static void pool(VoxelSource source, GlobalBlockStateRegistry registry, int sx, int sy, int sz, int maxVisited, PoolMetrics out) {
        if (source == null || registry == null || out == null) throw new IllegalArgumentException("source, registry and out must not be null");
        out.reset();
        if (sy < source.minY() || sy >= source.maxY()) {
            out.startRejected = true;
            return;
        }
        int startId = source.stateIdAt(sx, sy, sz);
        if (startId == VoxelSource.NULL_STATE) {
            out.startRejected = true;
            out.touchedUnloaded = true;
            return;
        }
        WDCFluidInfo start = registry.fluidInfoOf(startId);
        if (!start.present()) {
            out.startRejected = true;
            return;
        }
        WDCFluidInfo.Kind kind = start.kind();
        out.kind = kind == WDCFluidInfo.Kind.WATER ? PoolMetrics.KIND_WATER : kind == WDCFluidInfo.Kind.LAVA ? PoolMetrics.KIND_LAVA : PoolMetrics.KIND_OTHER;
        StateTest same = id -> {
            WDCFluidInfo info = registry.fluidInfoOf(id);
            return info.present() && info.kind() == kind;
        };
        FloodResult flood = new FloodResult();
        Flood.fill(source, sx, sy, sz, same, FloodResult.FACES, maxVisited, (x, y, z, id, depth) -> {
            WDCFluidInfo info = registry.fluidInfoOf(id);
            out.cells++;
            if (info.source()) out.sourceCells++;
            else out.flowingCells++;
            double height = Physics.fluidHeight(source, registry, info, x, y, z);
            out.volume += height;
            double top = y + height;
            if (Double.isNaN(out.surfaceY) || top > out.surfaceY) out.surfaceY = top;
            if (y < out.bottomY) out.bottomY = y;
            if (x < out.minX) out.minX = x;
            if (x > out.maxX) out.maxX = x;
            if (z < out.minZ) out.minZ = z;
            if (z > out.maxZ) out.maxZ = z;
            return true;
        }, flood);
        out.capped = flood.capped;
        out.touchedUnloaded = flood.touchedUnloaded;
        out.maxDepth = out.cells == 0 ? 0 : (int) Math.ceil(out.surfaceY) - out.bottomY;
    }

    public static void waterColumn(VoxelSource source, int x, int z, StateTest fluid, WaterColumn out) {
        if (source == null || fluid == null || out == null) throw new IllegalArgumentException("source, fluid and out must not be null");
        out.reset();
        if (!source.isLoaded(x, z)) return;
        out.loaded = true;
        out.surfaceY = source.topY(x, z, ColumnHeights.KIND_SURFACE);
        out.oceanFloorY = source.topY(x, z, ColumnHeights.KIND_FLOOR);
        int waterTop = source.topY(x, z, ColumnHeights.KIND_WATER);
        out.waterTopY = waterTop;
        if (waterTop == VoxelSource.UNKNOWN_HEIGHT) return;
        out.hasWater = true;
        int minY = source.minY();
        int y = waterTop;
        while (y >= minY) {
            int id = source.stateIdAt(x, y, z);
            if (id == VoxelSource.NULL_STATE || !fluid.test(id)) break;
            y--;
        }
        out.floorY = y;
        out.depth = waterTop - y;
        out.openWater = waterTop == out.surfaceY;
    }

    public static void counts(VoxelSource source, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, IntUnaryOperator kindOf, FluidCounts out) {
        if (source == null || kindOf == null || out == null) throw new IllegalArgumentException("source, kindOf and out must not be null");
        out.reset();
        WDCComposition composition = new WDCComposition();
        Composition.tally(source, minX, minY, minZ, maxX, maxY, maxZ, composition);
        for (int i = 0; i < composition.distinct; i++) {
            switch (kindOf.applyAsInt(composition.stateIds[i])) {
                case StateRules.FLUID_WATER -> out.water += composition.counts[i];
                case StateRules.FLUID_LAVA -> out.lava += composition.counts[i];
                case StateRules.FLUID_OTHER -> out.other += composition.counts[i];
                default -> {
                }
            }
        }
        out.total = composition.total;
        out.unloadedColumns = composition.unloadedColumns;
    }
}

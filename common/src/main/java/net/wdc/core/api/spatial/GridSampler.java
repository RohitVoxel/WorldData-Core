package net.wdc.core.api.spatial;

import net.wdc.core.world.storage.ColumnHeights;

import java.util.ArrayList;
import java.util.List;

public final class GridSampler {

    private static final ThreadLocal<GridSampler> SHARED = ThreadLocal.withInitial(GridSampler::new);

    private int originX;
    private int originZ;
    private int cellsX;
    private int cellsZ;
    private int cellSize;
    private int stride;
    private int samplesPerAxis;
    private int[] sampled = new int[0];
    private int[] solid = new int[0];
    private int[] water = new int[0];
    private long[] solidSum = new long[0];
    private int[] minSolid = new int[0];
    private int[] maxSolid = new int[0];
    private boolean busy;

    private GridSampler() {}

    public GridSampler(int originX, int originZ, int cellsX, int cellsZ, int cellSize) {
        reset(originX, originZ, cellsX, cellsZ, cellSize);
    }

    public static GridSampler acquire(int originX, int originZ, int cellsX, int cellsZ, int cellSize) {
        GridSampler shared = SHARED.get();
        if (shared.busy) return new GridSampler(originX, originZ, cellsX, cellsZ, cellSize);
        shared.reset(originX, originZ, cellsX, cellsZ, cellSize);
        shared.busy = true;
        return shared;
    }

    public void release() {
        if (SHARED.get() == this) busy = false;
    }

    private void reset(int originX, int originZ, int cellsX, int cellsZ, int cellSize) {
        this.originX = originX;
        this.originZ = originZ;
        this.cellsX = cellsX;
        this.cellsZ = cellsZ;
        this.cellSize = cellSize;
        this.stride = Math.max(1, cellSize / 4);
        this.samplesPerAxis = (cellSize + stride - 1) / stride;
        int count = cellsX * cellsZ;
        if (sampled.length < count) {
            sampled = new int[count];
            solid = new int[count];
            water = new int[count];
            solidSum = new long[count];
            minSolid = new int[count];
            maxSolid = new int[count];
        } else {
            java.util.Arrays.fill(sampled, 0, count, 0);
            java.util.Arrays.fill(solid, 0, count, 0);
            java.util.Arrays.fill(water, 0, count, 0);
            java.util.Arrays.fill(solidSum, 0, count, 0L);
        }
        java.util.Arrays.fill(minSolid, 0, count, Integer.MAX_VALUE);
        java.util.Arrays.fill(maxSolid, 0, count, Integer.MIN_VALUE);
    }

    public int stride() {
        return stride;
    }

    public int samplesPerAxis() {
        return samplesPerAxis;
    }

    public void addChunk(int chunkX, int chunkZ, ColumnHeights heights) {
        if (heights == null) return;
        short[] solidTops = heights.rawArray(ColumnHeights.KIND_SOLID);
        short[] waterTops = heights.rawArray(ColumnHeights.KIND_WATER);
        short none = ColumnHeights.RAW_NONE;
        int chunkMinX = chunkX << 4;
        int chunkMinZ = chunkZ << 4;
        int firstX = Math.max(0, Math.floorDiv(chunkMinX - originX, cellSize));
        int lastX = Math.min(cellsX - 1, Math.floorDiv(chunkMinX + 15 - originX, cellSize));
        int firstZ = Math.max(0, Math.floorDiv(chunkMinZ - originZ, cellSize));
        int lastZ = Math.min(cellsZ - 1, Math.floorDiv(chunkMinZ + 15 - originZ, cellSize));
        for (int iz = firstZ; iz <= lastZ; iz++) {
            int cellMinZ = originZ + iz * cellSize;
            for (int ix = firstX; ix <= lastX; ix++) {
                int cellMinX = originX + ix * cellSize;
                int cell = iz * cellsX + ix;
                int localSampled = 0;
                int localSolid = 0;
                int localWater = 0;
                long localSum = 0L;
                int localMin = minSolid[cell];
                int localMax = maxSolid[cell];
                for (int sz = 0; sz < samplesPerAxis; sz++) {
                    int z = cellMinZ + Math.min(cellSize - 1, sz * stride + stride / 2);
                    if ((z >> 4) != chunkZ) continue;
                    int localZ = z & 15;
                    for (int sx = 0; sx < samplesPerAxis; sx++) {
                        int x = cellMinX + Math.min(cellSize - 1, sx * stride + stride / 2);
                        if ((x >> 4) != chunkX) continue;
                        int column = ((x & 15) << 4) | localZ;
                        localSampled++;
                        short top = solidTops == null ? none : solidTops[column];
                        if (top != none) {
                            localSolid++;
                            localSum += top;
                            if (top < localMin) localMin = top;
                            if (top > localMax) localMax = top;
                        }
                        if (waterTops != null && waterTops[column] != none) localWater++;
                    }
                }
                sampled[cell] += localSampled;
                solid[cell] += localSolid;
                water[cell] += localWater;
                solidSum[cell] += localSum;
                minSolid[cell] = localMin;
                maxSolid[cell] = localMax;
            }
        }
    }

    public List<WDCGridCell> finish() {
        List<WDCGridCell> cells = new ArrayList<>(cellsX * cellsZ);
        for (int iz = 0; iz < cellsZ; iz++) {
            for (int ix = 0; ix < cellsX; ix++) {
                int cell = iz * cellsX + ix;
                int solidCount = solid[cell];
                double average = solidCount > 0 ? solidSum[cell] / (double) solidCount : Double.NaN;
                int min = solidCount == 0 ? ColumnHeights.UNKNOWN : minSolid[cell];
                int max = solidCount == 0 ? ColumnHeights.UNKNOWN : maxSolid[cell];
                double waterFraction = sampled[cell] > 0 ? water[cell] / (double) sampled[cell] : 0.0;
                cells.add(new WDCGridCell(originX + ix * cellSize, originZ + iz * cellSize, cellSize, sampled[cell],
                        solidCount, average, min, max, waterFraction));
            }
        }
        return cells;
    }
}

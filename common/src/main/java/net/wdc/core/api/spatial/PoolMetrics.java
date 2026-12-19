package net.wdc.core.api.spatial;

public final class PoolMetrics {

    public static final int KIND_NONE = 0;
    public static final int KIND_WATER = 1;
    public static final int KIND_LAVA = 2;
    public static final int KIND_OTHER = 3;

    public int kind;
    public int cells;
    public int sourceCells;
    public int flowingCells;
    public double volume;
    public double surfaceY;
    public int bottomY;
    public int minX;
    public int minZ;
    public int maxX;
    public int maxZ;
    public int maxDepth;
    public boolean capped;
    public boolean touchedUnloaded;
    public boolean startRejected;

    public PoolMetrics() {
        reset();
    }

    public void reset() {
        kind = KIND_NONE;
        cells = 0;
        sourceCells = 0;
        flowingCells = 0;
        volume = 0.0;
        surfaceY = Double.NaN;
        bottomY = Integer.MAX_VALUE;
        minX = Integer.MAX_VALUE;
        minZ = Integer.MAX_VALUE;
        maxX = Integer.MIN_VALUE;
        maxZ = Integer.MIN_VALUE;
        maxDepth = 0;
        capped = false;
        touchedUnloaded = false;
        startRejected = false;
    }
}

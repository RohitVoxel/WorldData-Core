package net.wdc.core.api.spatial;

public final class WaterColumn {

    public static final int UNKNOWN = Integer.MIN_VALUE;

    public boolean loaded;
    public boolean hasWater;
    public int surfaceY = UNKNOWN;
    public int waterTopY = UNKNOWN;
    public int floorY = UNKNOWN;
    public int oceanFloorY = UNKNOWN;
    public int depth;
    public boolean openWater;

    public void reset() {
        loaded = false;
        hasWater = false;
        surfaceY = UNKNOWN;
        waterTopY = UNKNOWN;
        floorY = UNKNOWN;
        oceanFloorY = UNKNOWN;
        depth = 0;
        openWater = false;
    }
}

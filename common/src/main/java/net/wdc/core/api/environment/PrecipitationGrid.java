package net.wdc.core.api.environment;

public final class PrecipitationGrid {

    public static final int UNKNOWN = Integer.MIN_VALUE;
    public static final int NO_STATE = -1;

    public final int[] surfaceY;
    public final int[] stateId;
    private final int maxRadius;
    public int radius;
    public int side;
    public int centerX;
    public int centerZ;
    public int filled;

    public PrecipitationGrid(int maxRadius) {
        if (maxRadius < 0) throw new IllegalArgumentException("maxRadius must not be negative");
        this.maxRadius = maxRadius;
        int side = maxRadius * 2 + 1;
        surfaceY = new int[side * side];
        stateId = new int[side * side];
    }

    public int capacityRadius() {
        return maxRadius;
    }

    public int index(int offsetX, int offsetZ) {
        return (offsetZ + radius) * side + offsetX + radius;
    }

    public static int cellsFor(int radius) {
        int side = radius * 2 + 1;
        return side * side;
    }
}

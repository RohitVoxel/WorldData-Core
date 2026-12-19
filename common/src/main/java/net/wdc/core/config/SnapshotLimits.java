package net.wdc.core.config;

public final class SnapshotLimits {

    public static final int DEFAULT_REGION_RADIUS = 8;
    public static final int HARD_REGION_RADIUS = 32;

    private SnapshotLimits() {}

    public static int clamp(int radius) {
        if (radius < 0) return DEFAULT_REGION_RADIUS;
        return Math.min(radius, HARD_REGION_RADIUS);
    }
}

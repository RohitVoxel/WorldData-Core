package net.wdc.core.api.environment;

public final class EnclosureMetrics {

    public static final double NONE = -1.0;

    public boolean loaded;
    public int maxRadius;
    public int maxVisited;
    public double ceilingHeight = NONE;
    public double floorDistance = NONE;
    public double minWallClearance = NONE;
    public double maxWallClearance = NONE;
    public double averageWallClearance = NONE;
    public int volume;
    public boolean enclosed;
    public boolean escaped;
    public boolean capped;
    public boolean touchedUnloaded;
    public int extentX;
    public int extentY;
    public int extentZ;
    public int visited;

    public void reset() {
        loaded = false;
        maxRadius = 0;
        maxVisited = 0;
        ceilingHeight = NONE;
        floorDistance = NONE;
        minWallClearance = NONE;
        maxWallClearance = NONE;
        averageWallClearance = NONE;
        volume = 0;
        enclosed = false;
        escaped = false;
        capped = false;
        touchedUnloaded = false;
        extentX = 0;
        extentY = 0;
        extentZ = 0;
        visited = 0;
    }
}

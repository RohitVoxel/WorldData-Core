package net.wdc.core.api.terrain;

public final class SafeSpotResult {

    public boolean found;
    public int x;
    public int y;
    public int z;
    public int distanceSquared;
    public int columnsScanned;
    public int unloadedColumns;

    public void reset() {
        found = false;
        x = 0;
        y = 0;
        z = 0;
        distanceSquared = 0;
        columnsScanned = 0;
        unloadedColumns = 0;
    }
}

package net.wdc.core.api.terrain;

public final class SiteResult {

    public boolean found;
    public int x;
    public int z;
    public int minGround;
    public int maxGround;
    public int range;
    public int distanceSquared;
    public long windowsTested;
    public int unusableColumns;
    public int unloadedColumns;

    public void reset() {
        found = false;
        x = 0;
        z = 0;
        minGround = 0;
        maxGround = 0;
        range = 0;
        distanceSquared = 0;
        windowsTested = 0L;
        unusableColumns = 0;
        unloadedColumns = 0;
    }
}

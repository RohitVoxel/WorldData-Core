package net.wdc.core.api.spatial;

public final class SpawnCandidates {

    public int[] x = new int[0];
    public int[] y = new int[0];
    public int[] z = new int[0];
    public int[] distanceSquared = new int[0];
    public int count;
    public int columnsScanned;
    public int unloadedColumns;
    public int lightUnknown;
    public boolean capped;

    public void reset() {
        count = 0;
        columnsScanned = 0;
        unloadedColumns = 0;
        lightUnknown = 0;
        capped = false;
    }

    public void ensure(int capacity) {
        if (x.length >= capacity) return;
        x = new int[capacity];
        y = new int[capacity];
        z = new int[capacity];
        distanceSquared = new int[capacity];
    }
}

package net.wdc.core.api.spatial;

public final class NextMatch {

    public boolean found;
    public boolean exhausted;
    public int x;
    public int y;
    public int z;
    public int stateId;
    public long nextIndex;
    public int reads;
    public long unloadedCells;

    public void reset() {
        found = false;
        exhausted = false;
        x = 0;
        y = 0;
        z = 0;
        stateId = -1;
        nextIndex = 0L;
        reads = 0;
        unloadedCells = 0L;
    }
}

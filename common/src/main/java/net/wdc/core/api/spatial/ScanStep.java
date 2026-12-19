package net.wdc.core.api.spatial;

public final class ScanStep {

    public long next;
    public int reads;
    public int matches;
    public long unloadedCells;
    public boolean stopped;
    public boolean exhausted;
    public boolean budgetReached;

    public void reset() {
        next = 0L;
        reads = 0;
        matches = 0;
        unloadedCells = 0L;
        stopped = false;
        exhausted = false;
        budgetReached = false;
    }
}

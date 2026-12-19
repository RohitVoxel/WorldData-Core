package net.wdc.core.api.spatial;

public final class SymmetryResult {

    public boolean symmetric;
    public long compared;
    public long mismatches;
    public long unloadedCells;
    public int firstX;
    public int firstY;
    public int firstZ;
    public int firstImageX;
    public int firstImageY;
    public int firstImageZ;

    public void reset() {
        symmetric = false;
        compared = 0L;
        mismatches = 0L;
        unloadedCells = 0L;
        firstX = 0;
        firstY = 0;
        firstZ = 0;
        firstImageX = 0;
        firstImageY = 0;
        firstImageZ = 0;
    }
}

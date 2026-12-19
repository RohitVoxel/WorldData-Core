package net.wdc.core.api.terrain;

public final class ClearanceReport {

    public boolean clear;
    public long obstructions;
    public long unloadedCells;
    public int firstX;
    public int firstY;
    public int firstZ;
    public int columns;
    public int supportedColumns;

    public void reset() {
        clear = false;
        obstructions = 0L;
        unloadedCells = 0L;
        firstX = 0;
        firstY = 0;
        firstZ = 0;
        columns = 0;
        supportedColumns = 0;
    }

    public double supportedFraction() {
        return columns == 0 ? 0.0 : (double) supportedColumns / (double) columns;
    }
}

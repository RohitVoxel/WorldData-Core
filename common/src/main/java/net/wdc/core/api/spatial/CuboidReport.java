package net.wdc.core.api.spatial;

public final class CuboidReport {

    public static final int NONE = 0;
    public static final int SHELL = 1;
    public static final int CORNER = 2;
    public static final int INTERIOR = 3;
    public static final int UNLOADED = 4;

    public boolean valid;
    public long shellCells;
    public long cornerCells;
    public long interiorCells;
    public long shellMismatches;
    public long cornerMismatches;
    public long interiorMismatches;
    public long unloadedCells;
    public int firstKind;
    public int firstX;
    public int firstY;
    public int firstZ;

    public void reset() {
        valid = false;
        shellCells = 0L;
        cornerCells = 0L;
        interiorCells = 0L;
        shellMismatches = 0L;
        cornerMismatches = 0L;
        interiorMismatches = 0L;
        unloadedCells = 0L;
        firstKind = NONE;
        firstX = 0;
        firstY = 0;
        firstZ = 0;
    }
}

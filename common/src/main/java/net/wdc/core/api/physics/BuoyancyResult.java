package net.wdc.core.api.physics;

public final class BuoyancyResult {

    public double waterRatio;
    public double lavaRatio;
    public double otherRatio;
    public double submergedRatio;
    public boolean hasWater;
    public boolean hasLava;
    public boolean hasOtherFluid;
    public double waterSurfaceY;
    public double lavaSurfaceY;
    public double otherSurfaceY;
    public double waterDepth;
    public double lavaDepth;
    public double otherDepth;
    public int fluidCells;
    public int cellsRead;
    public int unloadedCells;

    public void reset() {
        waterRatio = 0.0;
        lavaRatio = 0.0;
        otherRatio = 0.0;
        submergedRatio = 0.0;
        hasWater = false;
        hasLava = false;
        hasOtherFluid = false;
        waterSurfaceY = Double.NaN;
        lavaSurfaceY = Double.NaN;
        otherSurfaceY = Double.NaN;
        waterDepth = 0.0;
        lavaDepth = 0.0;
        otherDepth = 0.0;
        fluidCells = 0;
        cellsRead = 0;
        unloadedCells = 0;
    }

    public BuoyancyResult() {
        reset();
    }
}

package net.wdc.core.api.physics;

public final class SupportResult {

    public boolean found;
    public double supportY;
    public double drop;
    public double coverage;
    public int supportStateId;
    public int supportClass;
    public double slidePosX;
    public double slideNegX;
    public double slidePosZ;
    public double slideNegZ;
    public boolean uncertain;
    public int unloadedCells;

    public SupportResult() {
        reset();
    }

    public void reset() {
        found = false;
        supportY = Double.NaN;
        drop = Double.NaN;
        coverage = 0.0;
        supportStateId = -1;
        supportClass = 0;
        slidePosX = 0.0;
        slideNegX = 0.0;
        slidePosZ = 0.0;
        slideNegZ = 0.0;
        uncertain = false;
        unloadedCells = 0;
    }
}

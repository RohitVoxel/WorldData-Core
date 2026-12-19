package net.wdc.core.api.terrain;

public final class SurfaceSpot {

    public static final int FOUND = 0;
    public static final int UNLOADED = 1;
    public static final int NO_GROUND = 2;

    public int status;
    public int groundY;
    public int standY;
    public int stateId;
    public int fluidDepth;
    public int fluidTopY;

    public void reset() {
        status = NO_GROUND;
        groundY = Integer.MIN_VALUE;
        standY = Integer.MIN_VALUE;
        stateId = -1;
        fluidDepth = 0;
        fluidTopY = Integer.MIN_VALUE;
    }

    public boolean found() {
        return status == FOUND;
    }
}

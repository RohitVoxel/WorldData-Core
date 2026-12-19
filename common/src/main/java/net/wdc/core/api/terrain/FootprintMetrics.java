package net.wdc.core.api.terrain;

public final class FootprintMetrics {

    public int loadedColumns;
    public int unloadedColumns;
    public int minGround;
    public int maxGround;
    public double meanGround;
    public int range;
    public int maxStep;
    public int fluidColumns;
    public int lavaColumns;
    public int treeColumns;

    public void reset() {
        loadedColumns = 0;
        unloadedColumns = 0;
        minGround = 0;
        maxGround = 0;
        meanGround = 0.0;
        range = 0;
        maxStep = 0;
        fluidColumns = 0;
        lavaColumns = 0;
        treeColumns = 0;
    }
}

package net.wdc.core.api.acoustics;

public final class RoomProbeResult {

    public int raysRequested;
    public int raysFired;
    public boolean rayCountClamped;
    public double maxDistance;
    public int hits;
    public double enclosureRatio;
    public double averageWallDistance;
    public double averageRayDistance;
    public double minWallDistance;
    public double maxWallDistance;
    public double openSkyRatio;
    public double unloadedRatio;
    public final int[] materialHits = new int[MaterialWeights.CLASSES];
    public int voxels;

    public void reset() {
        raysRequested = 0;
        raysFired = 0;
        rayCountClamped = false;
        maxDistance = 0.0;
        hits = 0;
        enclosureRatio = 0.0;
        averageWallDistance = 0.0;
        averageRayDistance = 0.0;
        minWallDistance = 0.0;
        maxWallDistance = 0.0;
        openSkyRatio = 0.0;
        unloadedRatio = 0.0;
        java.util.Arrays.fill(materialHits, 0);
        voxels = 0;
    }

    public double materialShare(int materialClass) {
        if (hits == 0 || materialClass < 0 || materialClass >= MaterialWeights.CLASSES) return 0.0;
        return materialHits[materialClass] / (double) hits;
    }
}

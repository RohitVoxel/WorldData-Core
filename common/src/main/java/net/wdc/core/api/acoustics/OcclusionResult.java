package net.wdc.core.api.acoustics;

public final class OcclusionResult {

    public boolean blocked;
    public boolean complete = true;
    public boolean capped;
    public double distance;
    public double thickness;
    public double dampening;
    public int occluders;
    public final double[] materialThickness = new double[MaterialWeights.CLASSES];
    public int voxels;

    public void reset() {
        blocked = false;
        complete = true;
        capped = false;
        distance = 0.0;
        thickness = 0.0;
        dampening = 0.0;
        occluders = 0;
        java.util.Arrays.fill(materialThickness, 0.0);
        voxels = 0;
    }
}

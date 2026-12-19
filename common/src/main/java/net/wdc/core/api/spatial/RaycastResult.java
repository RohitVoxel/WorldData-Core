package net.wdc.core.api.spatial;

public final class RaycastResult {

    public static final int FACE_INSIDE = -1;
    public static final int FACE_NORTH = 0;
    public static final int FACE_SOUTH = 1;
    public static final int FACE_EAST = 2;
    public static final int FACE_WEST = 3;
    public static final int FACE_UP = 4;
    public static final int FACE_DOWN = 5;

    private static final int[] NORMAL_X = {0, 0, 1, -1, 0, 0};
    private static final int[] NORMAL_Y = {0, 0, 0, 0, 1, -1};
    private static final int[] NORMAL_Z = {-1, 1, 0, 0, 0, 0};

    public RaycastStatus status = RaycastStatus.MISS;
    public int x;
    public int y;
    public int z;
    public int stateId = -1;
    public int face = FACE_INSIDE;
    public double distance;
    public double hitX;
    public double hitY;
    public double hitZ;
    public int voxels;
    public boolean capped;

    public void reset() {
        status = RaycastStatus.MISS;
        x = 0;
        y = 0;
        z = 0;
        stateId = -1;
        face = FACE_INSIDE;
        distance = 0.0;
        hitX = 0.0;
        hitY = 0.0;
        hitZ = 0.0;
        voxels = 0;
        capped = false;
    }

    public boolean hit() {
        return status == RaycastStatus.HIT;
    }

    public static int normalX(int face) {
        return face < 0 || face > 5 ? 0 : NORMAL_X[face];
    }

    public static int normalY(int face) {
        return face < 0 || face > 5 ? 0 : NORMAL_Y[face];
    }

    public static int normalZ(int face) {
        return face < 0 || face > 5 ? 0 : NORMAL_Z[face];
    }

    public static int mask(int face) {
        return face < 0 || face > 5 ? 0 : 1 << face;
    }
}

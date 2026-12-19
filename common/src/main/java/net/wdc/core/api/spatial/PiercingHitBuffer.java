package net.wdc.core.api.spatial;

public final class PiercingHitBuffer {

    public final long[] positions;
    public final int[] faces;
    public final int[] stateIds;
    public final double[] distances;
    public int count;
    public RaycastStatus status = RaycastStatus.MISS;
    public boolean capped;
    public int stopX;
    public int stopY;
    public int stopZ;
    public int stopFace = RaycastResult.FACE_INSIDE;
    public int stopStateId = -1;
    public double stopDistance;
    public int voxels;

    public PiercingHitBuffer(int capacity) {
        if (capacity < 1) throw new IllegalArgumentException("capacity must be at least 1");
        positions = new long[capacity];
        faces = new int[capacity];
        stateIds = new int[capacity];
        distances = new double[capacity];
    }

    public int capacity() {
        return positions.length;
    }

    public void reset() {
        count = 0;
        status = RaycastStatus.MISS;
        capped = false;
        stopX = 0;
        stopY = 0;
        stopZ = 0;
        stopFace = RaycastResult.FACE_INSIDE;
        stopStateId = -1;
        stopDistance = 0.0;
        voxels = 0;
    }

    public boolean stopped() {
        return status == RaycastStatus.HIT;
    }

    public int x(int index) {
        return net.wdc.core.world.voxel.PosPack.x(positions[index]);
    }

    public int y(int index) {
        return net.wdc.core.world.voxel.PosPack.y(positions[index]);
    }

    public int z(int index) {
        return net.wdc.core.world.voxel.PosPack.z(positions[index]);
    }
}

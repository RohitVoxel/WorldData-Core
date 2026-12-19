package net.wdc.core.api.physics;

import net.wdc.core.world.voxel.PosPack;

import java.util.Arrays;

public final class ColliderBuffer {

    public static final int DEFAULT_LIMIT = 65536;
    public static final int MAX_PARTIAL_POSITIONS = 4096;

    public int limit = DEFAULT_LIMIT;
    public boolean capped;
    public int unloadedCells;
    public int cellsRead;
    public boolean partialUnresolved;

    private double[] boxes = new double[6 * 64];
    private int[] states = new int[64];
    private int count;
    private long[] partial = new long[16];
    private int partialCount;
    private int partialTotal;
    private double queryMinX;
    private double queryMinY;
    private double queryMinZ;
    private double queryMaxX;
    private double queryMaxY;
    private double queryMaxZ;

    public void reset() {
        count = 0;
        partialCount = 0;
        partialTotal = 0;
        capped = false;
        unloadedCells = 0;
        cellsRead = 0;
        partialUnresolved = false;
    }

    public void begin(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        reset();
        queryMinX = minX;
        queryMinY = minY;
        queryMinZ = minZ;
        queryMaxX = maxX;
        queryMaxY = maxY;
        queryMaxZ = maxZ;
    }

    public boolean offer(double x1, double y1, double z1, double x2, double y2, double z2, int stateId) {
        if (!(x1 < queryMaxX && x2 > queryMinX && y1 < queryMaxY && y2 > queryMinY && z1 < queryMaxZ && z2 > queryMinZ)) return true;
        if (count >= limit) {
            capped = true;
            return false;
        }
        if (count == states.length) {
            int next = count * 2;
            boxes = Arrays.copyOf(boxes, next * 6);
            states = Arrays.copyOf(states, next);
        }
        int at = count * 6;
        boxes[at] = x1;
        boxes[at + 1] = y1;
        boxes[at + 2] = z1;
        boxes[at + 3] = x2;
        boxes[at + 4] = y2;
        boxes[at + 5] = z2;
        states[count++] = stateId;
        return true;
    }

    public void markPartial(int x, int y, int z) {
        partialUnresolved = true;
        partialTotal++;
        if (partialCount >= MAX_PARTIAL_POSITIONS) return;
        if (partialCount == partial.length) partial = Arrays.copyOf(partial, partialCount * 2);
        partial[partialCount++] = PosPack.pack(x, y, z);
    }

    public int count() {
        return count;
    }

    public double minX(int index) {
        return boxes[index * 6];
    }

    public double minY(int index) {
        return boxes[index * 6 + 1];
    }

    public double minZ(int index) {
        return boxes[index * 6 + 2];
    }

    public double maxX(int index) {
        return boxes[index * 6 + 3];
    }

    public double maxY(int index) {
        return boxes[index * 6 + 4];
    }

    public double maxZ(int index) {
        return boxes[index * 6 + 5];
    }

    public int stateId(int index) {
        return states[index];
    }

    public int partialCount() {
        return partialCount;
    }

    public int partialTotal() {
        return partialTotal;
    }

    public long partialPosition(int index) {
        if (index < 0 || index >= partialCount) throw new IndexOutOfBoundsException("partial index " + index + " of " + partialCount);
        return partial[index];
    }
}

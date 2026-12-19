package net.wdc.core.api.spatial;

import java.util.Arrays;

public final class FloodResult {

    public static final int FACES = 6;
    public static final int EDGES = 18;
    public static final int CORNERS = 26;

    public int visited;
    public int maxDepth;
    public int minX;
    public int minY;
    public int minZ;
    public int maxX;
    public int maxY;
    public int maxZ;
    public boolean capped;
    public boolean touchedUnloaded;
    public boolean startRejected;
    public boolean stopped;

    private final boolean collect;
    private long[] positions = new long[0];
    private int stored;

    public FloodResult() {
        this(false);
    }

    private FloodResult(boolean collect) {
        this.collect = collect;
        reset();
    }

    public static FloodResult collecting() {
        return new FloodResult(true);
    }

    public boolean isCollecting() {
        return collect;
    }

    public void reset() {
        visited = 0;
        maxDepth = 0;
        minX = Integer.MAX_VALUE;
        minY = Integer.MAX_VALUE;
        minZ = Integer.MAX_VALUE;
        maxX = Integer.MIN_VALUE;
        maxY = Integer.MIN_VALUE;
        maxZ = Integer.MIN_VALUE;
        capped = false;
        touchedUnloaded = false;
        startRejected = false;
        stopped = false;
        stored = 0;
    }

    public void add(long packed) {
        if (!collect) return;
        if (stored == positions.length) positions = Arrays.copyOf(positions, Math.max(64, stored * 2));
        positions[stored++] = packed;
    }

    public void replacePositions(long[] ordered, int count) {
        if (!collect) return;
        positions = ordered;
        stored = count;
    }

    public int count() {
        return stored;
    }

    public long packedAt(int index) {
        if (index < 0 || index >= stored) throw new IndexOutOfBoundsException("index " + index + " of " + stored);
        return positions[index];
    }

    public long[] positionsCopy() {
        return Arrays.copyOf(positions, stored);
    }
}

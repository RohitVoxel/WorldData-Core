package net.wdc.core.api.physics;

import net.wdc.core.world.voxel.LongIndex;
import net.wdc.core.world.voxel.PosPack;

import java.util.Arrays;

public final class BlastResult {

    public int rays;
    public int raysEscaped;
    public int raysAbsorbed;
    public int unloadedRays;
    public int steps;
    public double maxReach;
    public int destroyedCount;

    private long[] destroyed = new long[64];
    private int[] hits = new int[64];
    private LongIndex index = new LongIndex(64);

    public BlastResult() {
        reset();
    }

    public void reset() {
        rays = 0;
        raysEscaped = 0;
        raysAbsorbed = 0;
        unloadedRays = 0;
        steps = 0;
        maxReach = 0.0;
        destroyedCount = 0;
        index = new LongIndex(64);
    }

    public void hit(int x, int y, int z) {
        long key = PosPack.pack(x, y, z);
        int at = index.get(key);
        if (at >= 0) {
            hits[at]++;
            return;
        }
        if (destroyedCount == destroyed.length) {
            destroyed = Arrays.copyOf(destroyed, destroyedCount * 2);
            hits = Arrays.copyOf(hits, destroyedCount * 2);
        }
        destroyed[destroyedCount] = key;
        hits[destroyedCount] = 1;
        index.putIfAbsent(key, destroyedCount);
        destroyedCount++;
    }

    public long position(int i) {
        if (i < 0 || i >= destroyedCount) throw new IndexOutOfBoundsException("index " + i + " of " + destroyedCount);
        return destroyed[i];
    }

    public int rayHits(int i) {
        if (i < 0 || i >= destroyedCount) throw new IndexOutOfBoundsException("index " + i + " of " + destroyedCount);
        return hits[i];
    }

    public long[] positions() {
        long[] copy = Arrays.copyOf(destroyed, destroyedCount);
        Arrays.sort(copy);
        return copy;
    }
}

package net.wdc.core.world.voxel;

import java.util.Arrays;

public final class IntCounts implements TallySink {

    private static final int EMPTY = Integer.MIN_VALUE;

    private int[] keys = new int[64];
    private int[] values = new int[64];
    private int size;

    public IntCounts() {
        Arrays.fill(keys, EMPTY);
    }

    @Override
    public void add(int key, int count) {
        if (count <= 0) return;
        if (key == EMPTY) throw new IllegalArgumentException("key is reserved");
        if ((size + 1) * 2 > keys.length) grow();
        int mask = keys.length - 1;
        int slot = mix(key) & mask;
        while (keys[slot] != EMPTY) {
            if (keys[slot] == key) {
                values[slot] += count;
                return;
            }
            slot = (slot + 1) & mask;
        }
        keys[slot] = key;
        values[slot] = count;
        size++;
    }

    public void increment(int key) {
        add(key, 1);
    }

    public int size() {
        return size;
    }

    public int get(int key) {
        int mask = keys.length - 1;
        int slot = mix(key) & mask;
        while (keys[slot] != EMPTY) {
            if (keys[slot] == key) return values[slot];
            slot = (slot + 1) & mask;
        }
        return 0;
    }

    public void copyTo(int[] outKeys, int[] outCounts) {
        int n = 0;
        for (int i = 0; i < keys.length; i++) {
            if (keys[i] == EMPTY) continue;
            outKeys[n] = keys[i];
            outCounts[n] = values[i];
            n++;
        }
        sortParallel(outKeys, outCounts, n);
    }

    private static void sortParallel(int[] ids, int[] counts, int n) {
        long[] packed = new long[n];
        for (int i = 0; i < n; i++) packed[i] = ((long) ids[i] << 32) | (counts[i] & 0xFFFFFFFFL);
        Arrays.sort(packed);
        for (int i = 0; i < n; i++) {
            ids[i] = (int) (packed[i] >> 32);
            counts[i] = (int) packed[i];
        }
    }

    private static int mix(int key) {
        int h = key * 0x9E3779B1;
        return h ^ (h >>> 15);
    }

    private void grow() {
        int[] oldKeys = keys;
        int[] oldValues = values;
        keys = new int[oldKeys.length * 2];
        values = new int[oldKeys.length * 2];
        Arrays.fill(keys, EMPTY);
        size = 0;
        for (int i = 0; i < oldKeys.length; i++) if (oldKeys[i] != EMPTY) add(oldKeys[i], oldValues[i]);
    }
}

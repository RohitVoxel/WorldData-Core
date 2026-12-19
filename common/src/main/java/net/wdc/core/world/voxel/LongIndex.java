package net.wdc.core.world.voxel;

import java.util.Arrays;

public final class LongIndex {

    private long[] keys;
    private int[] values;
    private int size;
    private int mask;

    public LongIndex(int expected) {
        int capacity = 16;
        while (capacity < expected * 2) capacity <<= 1;
        keys = new long[capacity];
        values = new int[capacity];
        Arrays.fill(values, -1);
        mask = capacity - 1;
    }

    private static int mix(long key) {
        long h = key * 0x9E3779B97F4A7C15L;
        return (int) (h ^ (h >>> 32));
    }

    public int size() {
        return size;
    }

    public int get(long key) {
        int slot = mix(key) & mask;
        while (values[slot] != -1) {
            if (keys[slot] == key) return values[slot];
            slot = (slot + 1) & mask;
        }
        return -1;
    }

    public boolean contains(long key) {
        return get(key) != -1;
    }

    public boolean putIfAbsent(long key, int value) {
        if (value < 0) throw new IllegalArgumentException("value must not be negative");
        if ((size + 1) * 2 > keys.length) grow();
        int slot = mix(key) & mask;
        while (values[slot] != -1) {
            if (keys[slot] == key) return false;
            slot = (slot + 1) & mask;
        }
        keys[slot] = key;
        values[slot] = value;
        size++;
        return true;
    }

    private void grow() {
        long[] oldKeys = keys;
        int[] oldValues = values;
        int capacity = oldKeys.length * 2;
        keys = new long[capacity];
        values = new int[capacity];
        Arrays.fill(values, -1);
        mask = capacity - 1;
        size = 0;
        for (int i = 0; i < oldKeys.length; i++) if (oldValues[i] != -1) putIfAbsent(oldKeys[i], oldValues[i]);
    }
}

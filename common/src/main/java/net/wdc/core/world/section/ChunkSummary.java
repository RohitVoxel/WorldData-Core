package net.wdc.core.world.section;

import java.util.Arrays;
import java.util.function.IntPredicate;

public final class ChunkSummary {

    private static final int EMPTY = -1;

    private int[] ids = new int[32];
    private int[] counts = new int[32];
    private long[] masks = new long[32];
    private int[] table = new int[128];
    private int size;
    private long globalMask;
    private long verifiedTick = Long.MIN_VALUE;

    public ChunkSummary() {
        Arrays.fill(table, EMPTY);
    }

    public int size() {
        return size;
    }

    public int idAt(int entry) {
        return ids[entry];
    }

    public int countAt(int entry) {
        return counts[entry];
    }

    public long maskAt(int entry) {
        return masks[entry];
    }

    public long globalMask() {
        return globalMask;
    }

    public void markGlobal(int section) {
        globalMask |= 1L << section;
    }

    public long verifiedTick() {
        return verifiedTick;
    }

    public void verified(long tick) {
        verifiedTick = tick;
    }

    public int indexOf(int stateId) {
        int[] t = table;
        int mask = t.length - 1;
        int probe = (stateId * 0x9E3779B1) >>> 7 & mask;
        for (;;) {
            int entry = t[probe];
            if (entry == EMPTY) return -1;
            if (ids[entry] == stateId) return entry;
            probe = (probe + 1) & mask;
        }
    }

    public int chunkCount(int stateId) {
        int entry = indexOf(stateId);
        return entry < 0 ? 0 : counts[entry];
    }

    public long sectionMask(int stateId) {
        int entry = indexOf(stateId);
        return entry < 0 ? 0L : masks[entry];
    }

    public void add(int stateId, int section, int count) {
        if (count <= 0) return;
        int entry = indexOf(stateId);
        if (entry < 0) entry = append(stateId);
        counts[entry] += count;
        masks[entry] |= 1L << section;
    }

    public boolean adjust(int stateId, int section, int delta, boolean presentInSection) {
        int entry = indexOf(stateId);
        if (entry < 0) {
            if (delta <= 0) return false;
            entry = append(stateId);
        }
        int next = counts[entry] + delta;
        if (next < 0) return false;
        counts[entry] = next;
        if (presentInSection) masks[entry] |= 1L << section;
        else masks[entry] &= ~(1L << section);
        return true;
    }

    public int countMatching(IntPredicate matcher) {
        int total = 0;
        for (int entry = 0; entry < size; entry++) {
            if (counts[entry] > 0 && matcher.test(ids[entry])) total += counts[entry];
        }
        return total;
    }

    public boolean hasMatching(IntPredicate matcher) {
        for (int entry = 0; entry < size; entry++) {
            if (counts[entry] > 0 && matcher.test(ids[entry])) return true;
        }
        return false;
    }

    public long sectionsMatching(IntPredicate matcher) {
        long union = globalMask;
        for (int entry = 0; entry < size; entry++) {
            if (counts[entry] > 0 && matcher.test(ids[entry])) union |= masks[entry];
        }
        return union;
    }

    public long estimatedBytes() {
        return 64L + 16L * 4 + 4L * ids.length + 4L * counts.length + 8L * masks.length + 4L * table.length;
    }

    private int append(int stateId) {
        if (size == ids.length) {
            int grown = size * 2;
            ids = Arrays.copyOf(ids, grown);
            counts = Arrays.copyOf(counts, grown);
            masks = Arrays.copyOf(masks, grown);
        }
        if ((size + 1) * 2 > table.length) rehash(table.length * 2);
        int entry = size++;
        ids[entry] = stateId;
        counts[entry] = 0;
        masks[entry] = 0L;
        insert(entry);
        return entry;
    }

    private void rehash(int length) {
        table = new int[length];
        Arrays.fill(table, EMPTY);
        for (int entry = 0; entry < size; entry++) insert(entry);
    }

    private void insert(int entry) {
        int mask = table.length - 1;
        int probe = (ids[entry] * 0x9E3779B1) >>> 7 & mask;
        while (table[probe] != EMPTY) probe = (probe + 1) & mask;
        table[probe] = entry;
    }
}

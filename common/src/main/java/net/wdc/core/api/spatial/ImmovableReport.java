package net.wdc.core.api.spatial;

import java.util.Arrays;

public final class ImmovableReport {

    public static final int UNBREAKABLE = 1;
    public static final int PISTON_BLOCKED = 2;
    public static final int BLOCK_ENTITY = 4;
    public static final int LIST_LIMIT = 256;

    public long scanned;
    public long unbreakable;
    public long pistonBlocked;
    public long blockEntities;
    public long movable;
    public long unloadedCells;
    public boolean listCapped;

    private long[] positions = new long[16];
    private int[] flags = new int[16];
    private int listed;

    public void reset() {
        scanned = 0L;
        unbreakable = 0L;
        pistonBlocked = 0L;
        blockEntities = 0L;
        movable = 0L;
        unloadedCells = 0L;
        listCapped = false;
        listed = 0;
    }

    public void list(long packed, int mask) {
        if (listed >= LIST_LIMIT) {
            listCapped = true;
            return;
        }
        if (listed == positions.length) {
            positions = Arrays.copyOf(positions, listed * 2);
            flags = Arrays.copyOf(flags, listed * 2);
        }
        positions[listed] = packed;
        flags[listed] = mask;
        listed++;
    }

    public int listed() {
        return listed;
    }

    public long packedAt(int index) {
        if (index < 0 || index >= listed) throw new IndexOutOfBoundsException("index " + index + " of " + listed);
        return positions[index];
    }

    public int flagsAt(int index) {
        if (index < 0 || index >= listed) throw new IndexOutOfBoundsException("index " + index + " of " + listed);
        return flags[index];
    }

    public boolean blocksAssembly() {
        return unbreakable > 0L || pistonBlocked > 0L;
    }
}

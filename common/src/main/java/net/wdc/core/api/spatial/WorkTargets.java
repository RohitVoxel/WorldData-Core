package net.wdc.core.api.spatial;

import net.wdc.core.world.voxel.PosPack;

import java.util.Arrays;

public final class WorkTargets {

    public boolean changed;
    public int sectionsChanged;
    public int sectionsChecked;
    public int count;
    public boolean capped;
    public int unloadedCells;

    private long[] positions = new long[16];

    public WorkTargets() {
        reset();
    }

    public void reset() {
        changed = false;
        sectionsChanged = 0;
        sectionsChecked = 0;
        count = 0;
        capped = false;
        unloadedCells = 0;
    }

    public void add(int x, int y, int z) {
        if (count == positions.length) positions = Arrays.copyOf(positions, count * 2);
        positions[count++] = PosPack.pack(x, y, z);
    }

    public long position(int index) {
        if (index < 0 || index >= count) throw new IndexOutOfBoundsException("index " + index + " of " + count);
        return positions[index];
    }

    public int x(int index) {
        return PosPack.x(position(index));
    }

    public int y(int index) {
        return PosPack.y(position(index));
    }

    public int z(int index) {
        return PosPack.z(position(index));
    }
}

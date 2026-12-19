package net.wdc.core.api.network;

import net.wdc.core.world.voxel.PosPack;

import java.util.Arrays;

public final class PipePath {

    public boolean found;
    public int length;
    public int visited;
    public boolean capped;
    public boolean touchedUnloaded;
    public boolean endpointRejected;

    private long[] cells = new long[0];

    public void reset() {
        found = false;
        length = 0;
        visited = 0;
        capped = false;
        touchedUnloaded = false;
        endpointRejected = false;
        cells = new long[0];
    }

    public void load(long[] path, int count) {
        cells = Arrays.copyOf(path, count);
        length = count;
    }

    public long cellAt(int index) {
        if (index < 0 || index >= length) throw new IndexOutOfBoundsException("index " + index + " of " + length);
        return cells[index];
    }

    public int x(int index) {
        return PosPack.x(cellAt(index));
    }

    public int y(int index) {
        return PosPack.y(cellAt(index));
    }

    public int z(int index) {
        return PosPack.z(cellAt(index));
    }
}

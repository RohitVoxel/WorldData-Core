package net.wdc.core.api.spatial;

import java.util.Arrays;

public final class WDCRegionPalette {

    public static final int UNLOADED = -1;

    private final int originX;
    private final int originY;
    private final int originZ;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final int[] palette;
    private final int paletteSize;
    private final int[] cells;
    private final int unloaded;

    private WDCRegionPalette(int originX, int originY, int originZ, int sizeX, int sizeY, int sizeZ, int[] palette, int paletteSize, int[] cells, int unloaded) {
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.palette = palette;
        this.paletteSize = paletteSize;
        this.cells = cells;
        this.unloaded = unloaded;
    }

    public static WDCRegionPalette of(int originX, int originY, int originZ, int sizeX, int sizeY, int sizeZ, int[] statesInLayerRowOrder) {
        if (sizeX < 1 || sizeY < 1 || sizeZ < 1) throw new IllegalArgumentException("sizes must be at least 1");
        long volume = (long) sizeX * sizeY * sizeZ;
        if (statesInLayerRowOrder == null || statesInLayerRowOrder.length != volume) throw new IllegalArgumentException("expected " + volume + " states");
        Writer writer = new Writer(originX, originY, originZ, sizeX, sizeY, sizeZ);
        for (int i = 0; i < statesInLayerRowOrder.length; i++) {
            if (statesInLayerRowOrder[i] < 0) writer.setUnloaded(i);
            else writer.set(i, statesInLayerRowOrder[i]);
        }
        return writer.finish();
    }

    public WDCRegionPalette movedTo(int newOriginX, int newOriginY, int newOriginZ) {
        return new WDCRegionPalette(newOriginX, newOriginY, newOriginZ, sizeX, sizeY, sizeZ, palette, paletteSize, cells, unloaded);
    }

    public int originX() { return originX; }
    public int originY() { return originY; }
    public int originZ() { return originZ; }
    public int sizeX() { return sizeX; }
    public int sizeY() { return sizeY; }
    public int sizeZ() { return sizeZ; }
    public int paletteSize() { return paletteSize; }
    public int unloadedCells() { return unloaded; }

    public long volume() {
        return (long) sizeX * sizeY * sizeZ;
    }

    public boolean contains(int x, int y, int z) {
        return x >= originX && x < originX + sizeX && y >= originY && y < originY + sizeY && z >= originZ && z < originZ + sizeZ;
    }

    private int index(int x, int y, int z) {
        return ((y - originY) * sizeZ + (z - originZ)) * sizeX + (x - originX);
    }

    public int indexAt(int x, int y, int z) {
        if (!contains(x, y, z)) return UNLOADED;
        return cells[index(x, y, z)];
    }

    public int stateAt(int x, int y, int z) {
        int slot = indexAt(x, y, z);
        return slot < 0 ? -1 : palette[slot];
    }

    public int stateOfIndex(int paletteIndex) {
        if (paletteIndex < 0 || paletteIndex >= paletteSize) throw new IndexOutOfBoundsException("palette index " + paletteIndex + " of " + paletteSize);
        return palette[paletteIndex];
    }

    public int countOf(int stateId) {
        int slot = -1;
        for (int i = 0; i < paletteSize; i++) if (palette[i] == stateId) slot = i;
        if (slot < 0) return 0;
        int count = 0;
        for (int cell : cells) if (cell == slot) count++;
        return count;
    }

    public int[] toStateArray() {
        int[] out = new int[cells.length];
        for (int i = 0; i < cells.length; i++) out[i] = cells[i] < 0 ? -1 : palette[cells[i]];
        return out;
    }

    public static final class Writer {
        private final int originX;
        private final int originY;
        private final int originZ;
        private final int sizeX;
        private final int sizeY;
        private final int sizeZ;
        private final int[] cells;
        private int[] palette = new int[16];
        private int paletteSize;
        private int unloaded;
        private int lastState = -2;
        private int lastSlot = -1;

        public Writer(int originX, int originY, int originZ, int sizeX, int sizeY, int sizeZ) {
            this.originX = originX;
            this.originY = originY;
            this.originZ = originZ;
            this.sizeX = sizeX;
            this.sizeY = sizeY;
            this.sizeZ = sizeZ;
            this.cells = new int[Math.toIntExact((long) sizeX * sizeY * sizeZ)];
        }

        public int length() {
            return cells.length;
        }

        private int[] hashKeys = new int[64];
        private int[] hashSlots = new int[64];
        private boolean hashReady;

        private int slotOf(int stateId) {
            if (stateId == lastState) return lastSlot;
            if (!hashReady) {
                Arrays.fill(hashSlots, -1);
                hashReady = true;
            }
            int mask = hashKeys.length - 1;
            int h = (stateId * 0x9E3779B1) >>> 7 & mask;
            while (hashSlots[h] != -1) {
                if (hashKeys[h] == stateId) {
                    lastState = stateId;
                    lastSlot = hashSlots[h];
                    return lastSlot;
                }
                h = (h + 1) & mask;
            }
            if (paletteSize == palette.length) palette = Arrays.copyOf(palette, paletteSize * 2);
            palette[paletteSize] = stateId;
            int slot = paletteSize++;
            hashKeys[h] = stateId;
            hashSlots[h] = slot;
            if (paletteSize * 2 > hashKeys.length) rehash();
            lastState = stateId;
            lastSlot = slot;
            return slot;
        }

        private void rehash() {
            int capacity = hashKeys.length * 2;
            hashKeys = new int[capacity];
            hashSlots = new int[capacity];
            Arrays.fill(hashSlots, -1);
            int mask = capacity - 1;
            for (int i = 0; i < paletteSize; i++) {
                int h = (palette[i] * 0x9E3779B1) >>> 7 & mask;
                while (hashSlots[h] != -1) h = (h + 1) & mask;
                hashKeys[h] = palette[i];
                hashSlots[h] = i;
            }
        }

        public void set(int index, int stateId) {
            cells[index] = slotOf(stateId);
        }

        public void fill(int from, int toExclusive, int stateId) {
            int slot = slotOf(stateId);
            Arrays.fill(cells, from, toExclusive, slot);
        }

        public void setUnloaded(int index) {
            cells[index] = UNLOADED;
            unloaded++;
        }

        public void fillUnloaded(int from, int toExclusive) {
            Arrays.fill(cells, from, toExclusive, UNLOADED);
            unloaded += toExclusive - from;
        }

        public WDCRegionPalette finish() {
            return new WDCRegionPalette(originX, originY, originZ, sizeX, sizeY, sizeZ, Arrays.copyOf(palette, paletteSize), paletteSize, cells, unloaded);
        }
    }
}

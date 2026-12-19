package net.wdc.core.api.maps;

import java.util.Arrays;

public final class ChunkSliceBuffer {

    public static final int COLUMNS = 256;
    public static final byte SOLID = 0;
    public static final byte OPEN_AIR = 1;
    public static final byte FLOOR_VISIBLE = 2;
    public static final byte UNLOADED = 3;
    public static final int NO_STATE = -1;
    public static final int NO_DEPTH = -1;

    public final byte[] kind = new byte[COLUMNS];
    public final int[] floorStateId = new int[COLUMNS];
    public final int[] depth = new int[COLUMNS];
    public final byte[] light = new byte[COLUMNS];
    public int chunkX;
    public int chunkZ;
    public int viewY;
    public int maxScanDepth;
    public boolean chunkLoaded;

    public static int index(int localX, int localZ) {
        return (localZ << 4) | localX;
    }

    public void reset() {
        Arrays.fill(kind, UNLOADED);
        Arrays.fill(floorStateId, NO_STATE);
        Arrays.fill(depth, NO_DEPTH);
        Arrays.fill(light, (byte) -1);
        chunkLoaded = false;
    }
}

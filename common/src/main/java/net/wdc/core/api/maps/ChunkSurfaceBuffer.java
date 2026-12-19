package net.wdc.core.api.maps;

import java.util.Arrays;

public final class ChunkSurfaceBuffer {

    public static final int COLUMNS = 256;
    public static final int UNKNOWN = Integer.MIN_VALUE;
    public static final int NO_STATE = -1;
    public static final int NO_BIOME = -1;
    public static final int NO_LIGHT = -1;

    public final int[] topY = new int[COLUMNS];
    public final int[] stateId = new int[COLUMNS];
    public final int[] fluidTopY = new int[COLUMNS];
    public final int[] floorStateId = new int[COLUMNS];
    public final int[] depth = new int[COLUMNS];
    public final int[] slopeNorth = new int[COLUMNS];
    public final int[] slopeSouth = new int[COLUMNS];
    public final int[] slopeEast = new int[COLUMNS];
    public final int[] slopeWest = new int[COLUMNS];
    public final int[] biome = new int[COLUMNS];
    public final byte[] skyLight = new byte[COLUMNS];
    public final byte[] blockLight = new byte[COLUMNS];
    public String[] biomeIds = new String[0];
    public int chunkX;
    public int chunkZ;
    public boolean chunkLoaded;
    public int filledColumns;

    public static int index(int localX, int localZ) {
        return (localZ << 4) | localX;
    }

    public void reset() {
        Arrays.fill(topY, UNKNOWN);
        Arrays.fill(stateId, NO_STATE);
        Arrays.fill(fluidTopY, UNKNOWN);
        Arrays.fill(floorStateId, NO_STATE);
        Arrays.fill(depth, 0);
        Arrays.fill(slopeNorth, 0);
        Arrays.fill(slopeSouth, 0);
        Arrays.fill(slopeEast, 0);
        Arrays.fill(slopeWest, 0);
        Arrays.fill(biome, NO_BIOME);
        Arrays.fill(skyLight, (byte) NO_LIGHT);
        Arrays.fill(blockLight, (byte) NO_LIGHT);
        biomeIds = new String[0];
        chunkLoaded = false;
        filledColumns = 0;
    }

    public String biomeIdAt(int localX, int localZ) {
        int index = biome[index(localX, localZ)];
        return index < 0 || index >= biomeIds.length ? null : biomeIds[index];
    }
}

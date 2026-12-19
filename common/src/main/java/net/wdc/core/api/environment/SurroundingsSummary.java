package net.wdc.core.api.environment;

import java.util.Arrays;

public final class SurroundingsSummary {

    public static final int AIR = 0;
    public static final int SOLID = 1;
    public static final int FOLIAGE = 2;
    public static final int WATER = 3;
    public static final int LAVA = 4;
    public static final int FIRE = 5;
    public static final int SNOW = 6;
    public static final int STONE = 7;
    public static final int LOGS = 8;
    public static final int LIGHT_EMITTING = 9;
    public static final int CATEGORIES = 10;
    public static final int UNKNOWN = Integer.MIN_VALUE;

    public final int[] counts = new int[CATEGORIES];
    public int radius;
    public int total;
    public int loadedColumns;
    public int unloadedColumns;
    public int undergroundDepth = UNKNOWN;
    public boolean skyExposed;
    public String[] biomeIds = new String[0];
    public int[] biomeCounts = new int[0];

    public void reset() {
        Arrays.fill(counts, 0);
        radius = 0;
        total = 0;
        loadedColumns = 0;
        unloadedColumns = 0;
        undergroundDepth = UNKNOWN;
        skyExposed = false;
        biomeIds = new String[0];
        biomeCounts = new int[0];
    }

    public double ratio(int category) {
        if (total == 0 || category < 0 || category >= CATEGORIES) return 0.0;
        return counts[category] / (double) total;
    }
}

package net.wdc.core.api.spatial;

public final class WDCComposition {

    public int[] stateIds = new int[0];
    public int[] counts = new int[0];
    public int distinct;
    public long total;
    public int loadedColumns;
    public int unloadedColumns;

    public void reset() {
        stateIds = new int[0];
        counts = new int[0];
        distinct = 0;
        total = 0L;
        loadedColumns = 0;
        unloadedColumns = 0;
    }

    public int count(int stateId) {
        for (int i = 0; i < distinct; i++) if (stateIds[i] == stateId) return counts[i];
        return 0;
    }
}

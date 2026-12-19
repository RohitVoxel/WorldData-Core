package net.wdc.core.api.spatial;

public final class StructureReport {

    public int blocks;
    public int minX;
    public int minY;
    public int minZ;
    public int maxX;
    public int maxY;
    public int maxZ;
    public int[] stateIds = new int[0];
    public int[] counts = new int[0];
    public int distinct;
    public boolean capped;
    public boolean touchedUnloaded;
    public boolean startRejected;

    public void reset() {
        blocks = 0;
        minX = Integer.MAX_VALUE;
        minY = Integer.MAX_VALUE;
        minZ = Integer.MAX_VALUE;
        maxX = Integer.MIN_VALUE;
        maxY = Integer.MIN_VALUE;
        maxZ = Integer.MIN_VALUE;
        stateIds = new int[0];
        counts = new int[0];
        distinct = 0;
        capped = false;
        touchedUnloaded = false;
        startRejected = false;
    }

    public int count(int stateId) {
        for (int i = 0; i < distinct; i++) if (stateIds[i] == stateId) return counts[i];
        return 0;
    }
}

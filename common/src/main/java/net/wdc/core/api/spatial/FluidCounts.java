package net.wdc.core.api.spatial;

public final class FluidCounts {

    public long water;
    public long lava;
    public long other;
    public long total;
    public int unloadedColumns;

    public void reset() {
        water = 0L;
        lava = 0L;
        other = 0L;
        total = 0L;
        unloadedColumns = 0;
    }

    public long fluid() {
        return water + lava + other;
    }
}

package net.wdc.core.api.spatial;

public record DiffSummary(long compared, long different, long unloaded, boolean stopped) {

    public boolean identical() {
        return different == 0L && unloaded == 0L;
    }
}

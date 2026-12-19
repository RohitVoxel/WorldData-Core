package net.wdc.core.api.spatial;

public record WDCCoverage(int chunks, int live, int unloaded) {

    public static final WDCCoverage EMPTY = new WDCCoverage(0, 0, 0);

    public int usable() {
        return live;
    }

    public int unavailable() {
        return chunks - live;
    }

    public boolean complete() {
        return chunks > 0 && live == chunks;
    }
}

package net.wdc.core.api.spatial;

import net.wdc.core.api.request.BlockMatcher;

public final class ScanCursor {

    private final int minX;
    private final int minY;
    private final int minZ;
    private final int maxX;
    private final int maxY;
    private final int maxZ;
    private final BlockMatcher matcher;
    private final long volume;
    private long next;
    private long matches;
    private long unloadedCells;

    private ScanCursor(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockMatcher matcher) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
        this.matcher = matcher;
        this.volume = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
    }

    public static ScanCursor over(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockMatcher matcher) {
        if (matcher == null) throw new IllegalArgumentException("matcher must not be null");
        if (maxX < minX || maxY < minY || maxZ < minZ) throw new IllegalArgumentException("the box is empty: min must not exceed max");
        return new ScanCursor(minX, minY, minZ, maxX, maxY, maxZ, matcher);
    }

    public int minX() { return minX; }
    public int minY() { return minY; }
    public int minZ() { return minZ; }
    public int maxX() { return maxX; }
    public int maxY() { return maxY; }
    public int maxZ() { return maxZ; }

    public BlockMatcher matcher() {
        return matcher;
    }

    public long volume() {
        return volume;
    }

    public long position() {
        return next;
    }

    public boolean done() {
        return next >= volume;
    }

    public double progress() {
        return volume == 0L ? 1.0 : (double) next / (double) volume;
    }

    public long matchesSoFar() {
        return matches;
    }

    public long unloadedCellsSkipped() {
        return unloadedCells;
    }

    public void reset() {
        next = 0L;
        matches = 0L;
        unloadedCells = 0L;
    }

    public void seek(long position) {
        if (position < 0L || position > volume) throw new IllegalArgumentException("position must be within 0.." + volume + " but was " + position);
        next = position;
    }

    public void record(ScanStep step) {
        next = step.next;
        matches += step.matches;
        unloadedCells += step.unloadedCells;
    }
}

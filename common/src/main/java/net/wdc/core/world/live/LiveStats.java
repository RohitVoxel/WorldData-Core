package net.wdc.core.world.live;

import java.util.concurrent.atomic.AtomicLong;

public final class LiveStats {

    private static final long CHUNK_BYTES = 120L;
    private static final long SECTION_BYTES = 112L;

    private static final AtomicLong CHUNKS = new AtomicLong();
    private static final AtomicLong SECTIONS = new AtomicLong();
    private static final AtomicLong COUNT_ARRAYS = new AtomicLong();
    private static final AtomicLong COUNT_BYTES = new AtomicLong();
    private static final AtomicLong COUNT_REBUILDS = new AtomicLong();

    private LiveStats() {}

    public record Snapshot(long chunks, long sections, long countArrays, long countRebuilds, long estimatedBytes) {}

    static void chunkBound(int sections) {
        CHUNKS.incrementAndGet();
        SECTIONS.addAndGet(sections);
    }

    static void chunkUnbound(int sections) {
        CHUNKS.decrementAndGet();
        SECTIONS.addAndGet(-sections);
    }

    static void tierBytes(long delta) {
        if (delta != 0L) COUNT_BYTES.addAndGet(delta);
    }

    static void warmTiers(int delta) {
        if (delta != 0) COUNT_ARRAYS.addAndGet(delta);
    }

    static void countsRebuilt() {
        COUNT_REBUILDS.incrementAndGet();
        net.wdc.core.debug.WDCOps.record(net.wdc.core.debug.WDCOps.Kind.BUILD);
    }

    public static Snapshot snapshot() {
        LiveTracker.drain();
        long chunks = Math.max(0L, CHUNKS.get());
        long sections = Math.max(0L, SECTIONS.get());
        long bytes = chunks * CHUNK_BYTES + sections * SECTION_BYTES + Math.max(0L, COUNT_BYTES.get());
        return new Snapshot(chunks, sections, Math.max(0L, COUNT_ARRAYS.get()), COUNT_REBUILDS.get(), bytes);
    }

    public static void resetForTests() {
        LiveTracker.clearForTests();
        CHUNKS.set(0L);
        SECTIONS.set(0L);
        COUNT_ARRAYS.set(0L);
        COUNT_BYTES.set(0L);
        COUNT_REBUILDS.set(0L);
    }
}

package net.wdc.core.debug;

import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.concurrent.atomic.LongAdder;

public final class WDCMetrics {

    private WDCMetrics() {}

    public enum Counter {
        HEIGHTS_BUILT,
        HEIGHTS_INCREMENTAL,
        SNAPSHOT_CACHE_HIT,
        SNAPSHOT_REBUILD,
        SNAPSHOT_REGION_REJECTED,
        LIGHT_READ_LIVE,
        LIGHT_READ_UNLOADED,
        LIGHT_READ_OFF_THREAD,
        RAYCAST_CALLS,
        RAYCAST_HITS,
        MAP_CALLS,
        ACOUSTIC_CALLS,
        ENVIRONMENT_CALLS,
        SCAN_CALLS,
        SCAN_CAP_HITS,
        SCAN_OFF_THREAD_REJECTED,
        SECTION_TIER_BUILT,
        SECTION_TIER_WARMED,
        CHUNK_SUMMARY_BUILT,
        SECTION_BUILD_DISCARDED,
        TAMPER_STRUCTURAL,
        TAMPER_SIGNATURE,
        TAMPER_WRITES,
        RAW_ACCESS_BENIGN
    }

    public enum Timer {
        SNAPSHOT_CAPTURE
    }

    public enum Rate {
        SNAPSHOTS
    }

    private static final LongAdder[] COUNTERS = newCounters();
    private static final Map<Timer, TimerStat> TIMERS = new EnumMap<>(Timer.class);
    private static final Map<Rate, RateTracker> RATES = new EnumMap<>(Rate.class);

    static {
        for (Timer t : Timer.values()) TIMERS.put(t, new TimerStat());
        for (Rate r : Rate.values()) RATES.put(r, new RateTracker());
    }

    private static LongAdder[] newCounters() {
        LongAdder[] adders = new LongAdder[Counter.values().length];
        for (int i = 0; i < adders.length; i++) adders[i] = new LongAdder();
        return adders;
    }

    public static void increment(Counter counter) { COUNTERS[counter.ordinal()].increment(); }

    public static void increment(Counter counter, long amount) { if (amount > 0L) COUNTERS[counter.ordinal()].add(amount); }
    public static void add(Counter counter, long amount) { COUNTERS[counter.ordinal()].add(amount); }
    public static long get(Counter counter) { return COUNTERS[counter.ordinal()].sum(); }
    public static void record(Timer timer, long nanos) { if (nanos >= 0) TIMERS.get(timer).record(nanos); }
    public static void mark(Rate rate) { RATES.get(rate).recordEvent(); }
    public static double ratePerSecond(Rate rate) { return RATES.get(rate).ratePerSecond(); }
    public static long startNanos() { return System.nanoTime(); }
    public static TimerSnapshot snapshot(Timer timer) { return TIMERS.get(timer).snapshot(); }

    public static void reset() {
        for (LongAdder v : COUNTERS) v.reset();
        for (TimerStat t : TIMERS.values()) t.reset();
        for (Rate r : Rate.values()) RATES.put(r, new RateTracker());
    }

    public record TimerSnapshot(long count, long totalNanos, double averageNanos, long p95Nanos, long p99Nanos, long maxNanos) {
        static final TimerSnapshot EMPTY = new TimerSnapshot(0L, 0L, 0.0, 0L, 0L, 0L);
    }

    private static final class TimerStat {
        private static final int RING_CAPACITY = 256;

        private final AtomicLongArray ring = new AtomicLongArray(RING_CAPACITY);
        private final AtomicLong writeIndex = new AtomicLong();
        private final AtomicLong count = new AtomicLong();
        private final AtomicLong total = new AtomicLong();
        private final AtomicLong max = new AtomicLong();

        void record(long nanos) {
            count.incrementAndGet();
            total.addAndGet(nanos);
            max.accumulateAndGet(nanos, Math::max);
            int slot = (int) (writeIndex.getAndIncrement() % RING_CAPACITY);
            ring.set(slot, nanos);
        }

        TimerSnapshot snapshot() {
            long n = count.get();
            if (n == 0) return TimerSnapshot.EMPTY;
            int filled = (int) Math.min(n, RING_CAPACITY);
            long[] samples = new long[filled];
            for (int i = 0; i < filled; i++) samples[i] = ring.get(i);
            java.util.Arrays.sort(samples);
            return new TimerSnapshot(n, total.get(), total.get() / (double) n,
                    percentile(samples, 0.95), percentile(samples, 0.99), max.get());
        }

        private static long percentile(long[] sorted, double p) {
            if (sorted.length == 0) return 0L;
            int idx = Math.max(0, Math.min(sorted.length - 1, (int) Math.ceil(p * sorted.length) - 1));
            return sorted[idx];
        }

        void reset() {
            for (int i = 0; i < RING_CAPACITY; i++) ring.set(i, 0L);
            writeIndex.set(0L); count.set(0L); total.set(0L); max.set(0L);
        }
    }
}

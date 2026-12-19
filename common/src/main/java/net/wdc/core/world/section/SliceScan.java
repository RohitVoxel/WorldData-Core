package net.wdc.core.world.section;

public final class SliceScan {

    public interface Sink {
        boolean cell(int index, int slot);
    }

    private static final int CELLS = SectionDecode.CELLS;
    private static final long LOW4 = 0x7777777777777777L;
    private static final long LOW8 = 0x7F7F7F7F7F7F7F7FL;
    private static final long ONES4 = 0x1111111111111111L;
    private static final long ONES8 = 0x0101010101010101L;

    private SliceScan() {}

    public static boolean stream(long[] raw, int bits, boolean[] hit, int hitCount, int firstHit, long activeSlices, int expected, Sink sink) {
        if (activeSlices == 0L || expected <= 0 || hitCount <= 0) return true;
        if (hitCount == 1 && bits == 4 && firstHit >= 0 && firstHit < 16) return swar4(raw, firstHit, activeSlices, expected, sink);
        if (hitCount == 1 && bits == 8 && firstHit >= 0 && firstHit < 256) return swar8(raw, firstHit, activeSlices, expected, sink);
        return decoded(raw, bits, hit, activeSlices, expected, sink);
    }

    private static boolean swar4(long[] raw, int slot, long active, int expected, Sink sink) {
        long broadcast = slot * ONES4;
        int remaining = expected;
        while (active != 0L) {
            int slice = Long.numberOfTrailingZeros(active);
            active &= active - 1L;
            int first = slice << 2;
            for (int wi = first; wi < first + 4; wi++) {
                long x = raw[wi] ^ broadcast;
                long y = ~(((x & LOW4) + LOW4) | x | LOW4);
                while (y != 0L) {
                    int lane = Long.numberOfTrailingZeros(y) >>> 2;
                    y &= y - 1L;
                    if (!sink.cell((wi << 4) + lane, slot)) return false;
                    if (--remaining == 0) return true;
                }
            }
        }
        return true;
    }

    private static boolean swar8(long[] raw, int slot, long active, int expected, Sink sink) {
        long broadcast = slot * ONES8;
        int remaining = expected;
        while (active != 0L) {
            int slice = Long.numberOfTrailingZeros(active);
            active &= active - 1L;
            int first = slice << 3;
            for (int wi = first; wi < first + 8; wi++) {
                long x = raw[wi] ^ broadcast;
                long y = ~(((x & LOW8) + LOW8) | x | LOW8);
                while (y != 0L) {
                    int lane = Long.numberOfTrailingZeros(y) >>> 3;
                    y &= y - 1L;
                    if (!sink.cell((wi << 3) + lane, slot)) return false;
                    if (--remaining == 0) return true;
                }
            }
        }
        return true;
    }

    private static boolean decoded(long[] raw, int bits, boolean[] hit, long active, int expected, Sink sink) {
        int per = 64 / bits;
        long mask = (1L << bits) - 1L;
        int remaining = expected;
        while (active != 0L) {
            int slice = Long.numberOfTrailingZeros(active);
            active &= active - 1L;
            int start = slice << 6;
            int end = Math.min(start + 64, CELLS);
            int cell = start / per;
            int sub = start - cell * per;
            long word = raw[cell] >>> (sub * bits);
            int left = per - sub;
            for (int index = start; index < end; index++) {
                int slot = (int) (word & mask);
                if (hit[slot]) {
                    if (!sink.cell(index, slot)) return false;
                    if (--remaining == 0) return true;
                }
                word >>>= bits;
                if (--left == 0 && index + 1 < end) {
                    cell++;
                    word = raw[cell];
                    left = per;
                }
            }
        }
        return true;
    }
}

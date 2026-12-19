package net.wdc.core.world.section;

public final class SectionSignature {

    private static final long GOLDEN = 0x9E3779B97F4A7C15L;
    private static final long STEP = GOLDEN * 4L;

    private SectionSignature() {}

    public static long weight(int wordIndex) {
        return ((long) wordIndex * GOLDEN) | 1L;
    }

    public static long of(long[] raw) {
        int length = raw.length;
        int quads = length & ~3;
        long r0 = 0L;
        long r1 = GOLDEN;
        long r2 = GOLDEN * 2L;
        long r3 = GOLDEN * 3L;
        long s0 = 0L;
        long s1 = 0L;
        long s2 = 0L;
        long s3 = 0L;
        int i = 0;
        for (; i < quads; i += 4) {
            s0 += raw[i] * (r0 | 1L);
            s1 += raw[i + 1] * (r1 | 1L);
            s2 += raw[i + 2] * (r2 | 1L);
            s3 += raw[i + 3] * (r3 | 1L);
            r0 += STEP;
            r1 += STEP;
            r2 += STEP;
            r3 += STEP;
        }
        long sum = s0 + s1 + s2 + s3;
        for (; i < length; i++) sum += raw[i] * weight(i);
        return sum;
    }

    public static long delta(int wordIndex, long oldWord, long newWord) {
        return (newWord - oldWord) * weight(wordIndex);
    }
}

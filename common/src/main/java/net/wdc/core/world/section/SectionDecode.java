package net.wdc.core.world.section;

public final class SectionDecode {

    public static final int CELLS = 4096;
    public static final int LUT_MIN_BITS = 5;
    public static final int LUT_MAX_BITS = 7;

    private static final short[] LUT = buildLut();

    private SectionDecode() {}

    private static short[] buildLut() {
        short[] table = new short[(LUT_MAX_BITS - LUT_MIN_BITS + 1) * CELLS];
        for (int bits = LUT_MIN_BITS; bits <= LUT_MAX_BITS; bits++) {
            int per = 64 / bits;
            int base = lutBase(bits);
            for (int index = 0; index < CELLS; index++) {
                int word = index / per;
                int shift = (index - word * per) * bits;
                table[base + index] = (short) ((word << 6) | shift);
            }
        }
        return table;
    }

    static short[] lut() {
        return LUT;
    }

    public static int lutBase(int bits) {
        return (bits - LUT_MIN_BITS) * CELLS;
    }

    public static int perLong(int bits) {
        return 64 / bits;
    }

    public static int wordCount(int bits) {
        int per = 64 / bits;
        return (CELLS + per - 1) / per;
    }

    public static int wordOf(int index, int bits) {
        return index / (64 / bits);
    }

    public static int shiftOf(int index, int bits) {
        int per = 64 / bits;
        return (index - index / per * per) * bits;
    }

    public static int cell(long[] raw, int bits, int index) {
        int per = 64 / bits;
        int word = index / per;
        int shift = (index - word * per) * bits;
        return (int) (raw[word] >>> shift & ((1L << bits) - 1L));
    }

    public static long withCell(long word, int shift, int bits, int slot) {
        long mask = (1L << bits) - 1L;
        return (word & ~(mask << shift)) | ((long) slot << shift);
    }
}

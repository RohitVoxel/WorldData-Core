package net.wdc.core.world.section;

public final class SectionBuild {

    private static final int CELLS = SectionDecode.CELLS;

    private SectionBuild() {}

    public static void fused(long[] raw, int bits, int[] counts) {
        if (bits < 1 || bits > 8) throw new IllegalArgumentException("bits must be 1..8 but was " + bits);
        if (raw.length != SectionDecode.wordCount(bits)) {
            throw new IllegalArgumentException("expected " + SectionDecode.wordCount(bits) + " words for " + bits + " bits but got " + raw.length);
        }
        if (counts.length < (1 << bits)) throw new IllegalArgumentException("counts must hold " + (1 << bits) + " entries");
        switch (bits) {
            case 4:
                fused4(raw, counts);
                break;
            case 5:
                fused5(raw, counts);
                break;
            case 6:
                fused6(raw, counts);
                break;
            case 7:
                fused7(raw, counts);
                break;
            case 8:
                fused8(raw, counts);
                break;
            default:
                fusedGeneric(raw, bits, counts);
                break;
        }
    }

    private static void fused4(long[] raw, int[] c) {
        for (int wi = 0; wi < 256; wi++) {
            long w = raw[wi];
            if (w == 0L) {
                c[0] += 16;
                continue;
            }
            for (int k = 0; k < 16; k++) {
                c[(int) (w & 15L)]++;
                w >>>= 4;
            }
        }
    }

    private static void fused8(long[] raw, int[] c) {
        for (int wi = 0; wi < 512; wi++) {
            long w = raw[wi];
            if (w == 0L) {
                c[0] += 8;
                continue;
            }
            for (int k = 0; k < 8; k++) {
                c[(int) (w & 255L)]++;
                w >>>= 8;
            }
        }
    }

    private static void fused5(long[] raw, int[] c) {
        for (int wi = 0; wi < 341; wi++) {
            long w = raw[wi];
            if (w == 0L) {
                c[0] += 12;
                continue;
            }
            for (int k = 0; k < 12; k++) {
                c[(int) (w & 31L)]++;
                w >>>= 5;
            }
        }
        long w = raw[341];
        for (int k = 0; k < 4; k++) {
            c[(int) (w & 31L)]++;
            w >>>= 5;
        }
    }

    private static void fused6(long[] raw, int[] c) {
        for (int wi = 0; wi < 409; wi++) {
            long w = raw[wi];
            if (w == 0L) {
                c[0] += 10;
                continue;
            }
            for (int k = 0; k < 10; k++) {
                c[(int) (w & 63L)]++;
                w >>>= 6;
            }
        }
        long w = raw[409];
        for (int k = 0; k < 6; k++) {
            c[(int) (w & 63L)]++;
            w >>>= 6;
        }
    }

    private static void fused7(long[] raw, int[] c) {
        for (int wi = 0; wi < 455; wi++) {
            long w = raw[wi];
            if (w == 0L) {
                c[0] += 9;
                continue;
            }
            for (int k = 0; k < 9; k++) {
                c[(int) (w & 127L)]++;
                w >>>= 7;
            }
        }
        long w = raw[455];
        c[(int) (w & 127L)]++;
    }

    private static void fusedGeneric(long[] raw, int bits, int[] c) {
        int per = 64 / bits;
        long mask = (1L << bits) - 1L;
        for (int wi = 0; wi < raw.length; wi++) {
            long w = raw[wi];
            int take = Math.min(per, CELLS - wi * per);
            if (w == 0L) {
                c[0] += take;
                continue;
            }
            for (int k = 0; k < take; k++) {
                c[(int) (w & mask)]++;
                w >>>= bits;
            }
        }
    }

    public static void fusedWithMasks(long[] raw, int bits, int[] counts, long[] masks) {
        if (bits < 1 || bits > 8) throw new IllegalArgumentException("bits must be 1..8 but was " + bits);
        if (raw.length != SectionDecode.wordCount(bits)) {
            throw new IllegalArgumentException("expected " + SectionDecode.wordCount(bits) + " words for " + bits + " bits but got " + raw.length);
        }
        if (counts.length < (1 << bits)) throw new IllegalArgumentException("counts must hold " + (1 << bits) + " entries");
        if (masks.length < (1 << bits)) throw new IllegalArgumentException("masks must hold " + (1 << bits) + " entries");
        if (bits == 4) {
            fusedMasks4(raw, counts, masks);
        } else if (bits == 8) {
            fusedMasks8(raw, counts, masks);
        } else {
            fusedMasksGeneric(raw, bits, counts, masks);
        }
    }

    private static void fusedMasks4(long[] raw, int[] c, long[] m) {
        for (int wi = 0; wi < 256; wi++) {
            long bit = 1L << (wi >>> 2);
            long w = raw[wi];
            if (w == 0L) {
                c[0] += 16;
                m[0] |= bit;
                continue;
            }
            for (int k = 0; k < 16; k++) {
                int slot = (int) (w & 15L);
                c[slot]++;
                m[slot] |= bit;
                w >>>= 4;
            }
        }
    }

    private static void fusedMasks8(long[] raw, int[] c, long[] m) {
        for (int wi = 0; wi < 512; wi++) {
            long bit = 1L << (wi >>> 3);
            long w = raw[wi];
            if (w == 0L) {
                c[0] += 8;
                m[0] |= bit;
                continue;
            }
            for (int k = 0; k < 8; k++) {
                int slot = (int) (w & 255L);
                c[slot]++;
                m[slot] |= bit;
                w >>>= 8;
            }
        }
    }

    private static void fusedMasksGeneric(long[] raw, int bits, int[] c, long[] m) {
        int per = 64 / bits;
        long mask = (1L << bits) - 1L;
        for (int wi = 0; wi < raw.length; wi++) {
            int base = wi * per;
            int take = Math.min(per, CELLS - base);
            long w = raw[wi];
            for (int k = 0; k < take; k++) {
                int slot = (int) (w & mask);
                c[slot]++;
                m[slot] |= 1L << ((base + k) >>> 6);
                w >>>= bits;
            }
        }
    }
}

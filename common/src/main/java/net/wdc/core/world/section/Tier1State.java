package net.wdc.core.world.section;

import java.util.Arrays;

public final class Tier1State {

    public static final int STALE = Integer.MIN_VALUE;

    public static final int MODE_NONE = 0;
    public static final int MODE_UNIFORM = 1;
    public static final int MODE_BITS4 = 2;
    public static final int MODE_BITS8 = 3;
    public static final int MODE_LUT = 4;
    public static final int MODE_DIV = 5;

    public static final int VERIFY_OK = 0;
    public static final int VERIFY_STRUCTURAL = 1;
    public static final int VERIFY_SIGNATURE = 2;
    public static final int VERIFY_WRITES = 3;
    public static final int VERIFY_RAW_ACCESS = 4;

    private static final int[] UNIFORM_COUNTS = {SectionDecode.CELLS};
    private static final long[] NO_WORDS = new long[0];
    private static final int[] NO_INTS = new int[0];

    public final Object data;
    public final int nonEmpty;
    public final int stamp;
    public final int mode;
    public final int bits;
    public final long[] raw;
    public final int[] ids;
    public final int[] tokens;
    public final int uniformId;
    public final int uniformToken;
    public final int[] counts;
    public final long[] sliceMasks;

    private final long slotMask;
    private final int lutBase;
    private final short[] lut;
    private final StorageProbe probe;
    private long signature;
    private boolean signed;
    private int writeStamp;
    private int rawStamp;

    private Tier1State(Object data, int nonEmpty, int stamp, int mode, int bits, long[] raw, int[] ids, int[] tokens,
                       int uniformId, int uniformToken, int[] counts, long[] sliceMasks, StorageProbe probe, long signature, boolean signed,
                       int writeStamp, int rawStamp) {
        this.data = data;
        this.nonEmpty = nonEmpty;
        this.stamp = stamp;
        this.mode = mode;
        this.bits = bits;
        this.raw = raw;
        this.ids = ids;
        this.tokens = tokens;
        this.uniformId = uniformId;
        this.uniformToken = uniformToken;
        this.counts = counts;
        this.sliceMasks = sliceMasks;
        this.probe = probe;
        this.signature = signature;
        this.signed = signed;
        this.writeStamp = writeStamp;
        this.rawStamp = rawStamp;
        this.slotMask = bits == 0 ? 0L : (1L << bits) - 1L;
        this.lutBase = mode == MODE_LUT ? SectionDecode.lutBase(bits) : 0;
        this.lut = mode == MODE_LUT ? SectionDecode.lut() : null;
    }

    public static Tier1State none(Object data, int nonEmpty, int stamp) {
        return new Tier1State(data, nonEmpty, stamp, MODE_NONE, 0, NO_WORDS, NO_INTS, NO_INTS, STALE, 0, null, null, null, 0L, false, 0, 0);
    }

    public static Tier1State uniform(Object data, int id, int token, int nonEmpty, int stamp) {
        return new Tier1State(data, nonEmpty, stamp, MODE_UNIFORM, 0, NO_WORDS, new int[]{id}, new int[]{token}, id, token, UNIFORM_COUNTS, null, null, 0L, false, 0, 0);
    }

    public static Tier1State packed(Object data, long[] raw, int bits, int[] ids, int[] tokens, int nonEmpty, int stamp) {
        return packed(data, raw, bits, ids, tokens, nonEmpty, stamp, null);
    }

    public static Tier1State packed(Object data, long[] raw, int bits, int[] ids, int[] tokens, int nonEmpty, int stamp, StorageProbe probe) {
        if (bits < 1 || bits > 8 || raw == null || raw.length != SectionDecode.wordCount(bits) || ids.length != tokens.length || ids.length == 0) {
            return none(data, nonEmpty, stamp);
        }
        int mode = bits == 4 ? MODE_BITS4 : bits == 8 ? MODE_BITS8 : bits >= SectionDecode.LUT_MIN_BITS && bits <= SectionDecode.LUT_MAX_BITS ? MODE_LUT : MODE_DIV;
        int writes = probe == null ? 0 : probe.wdc$writes();
        int rawAccess = probe == null ? 0 : probe.wdc$rawAccesses();
        return new Tier1State(data, nonEmpty, stamp, mode, bits, raw, ids, tokens, STALE, 0, null, null, probe, 0L, false, writes, rawAccess);
    }

    public boolean isPacked() {
        return mode >= MODE_BITS4;
    }

    public boolean isUniform() {
        return mode == MODE_UNIFORM;
    }

    public boolean isUsable() {
        return mode != MODE_NONE;
    }

    public boolean isWarm() {
        return counts != null;
    }

    public long signature() {
        return signature;
    }

    public int idAt(int index) {
        switch (mode) {
            case MODE_UNIFORM:
                return uniformId;
            case MODE_BITS4: {
                int slot = (int) (raw[index >>> 4] >>> ((index & 15) << 2)) & 15;
                int[] table = ids;
                return slot < table.length ? table[slot] : STALE;
            }
            case MODE_BITS8: {
                int slot = (int) (raw[index >>> 3] >>> ((index & 7) << 3)) & 255;
                int[] table = ids;
                return slot < table.length ? table[slot] : STALE;
            }
            default:
                return idAtOther(index);
        }
    }

    public int tokenAt(int index) {
        switch (mode) {
            case MODE_UNIFORM:
                return uniformToken;
            case MODE_BITS4: {
                int slot = (int) (raw[index >>> 4] >>> ((index & 15) << 2)) & 15;
                int[] table = tokens;
                return slot < table.length ? table[slot] : STALE;
            }
            case MODE_BITS8: {
                int slot = (int) (raw[index >>> 3] >>> ((index & 7) << 3)) & 255;
                int[] table = tokens;
                return slot < table.length ? table[slot] : STALE;
            }
            default:
                return tokenAtOther(index);
        }
    }

    public int slotAt(int index) {
        switch (mode) {
            case MODE_BITS4:
                return (int) (raw[index >>> 4] >>> ((index & 15) << 2)) & 15;
            case MODE_BITS8:
                return (int) (raw[index >>> 3] >>> ((index & 7) << 3)) & 255;
            case MODE_LUT: {
                int packed = lut[lutBase + index];
                return (int) (raw[packed >>> 6] >>> (packed & 63) & slotMask);
            }
            case MODE_DIV:
                return SectionDecode.cell(raw, bits, index);
            case MODE_UNIFORM:
                return 0;
            default:
                return -1;
        }
    }

    private int idAtOther(int index) {
        if (mode < MODE_LUT) return STALE;
        int slot = slotAt(index);
        int[] table = ids;
        return slot < table.length ? table[slot] : STALE;
    }

    private int tokenAtOther(int index) {
        if (mode < MODE_LUT) return STALE;
        int slot = slotAt(index);
        int[] table = tokens;
        return slot < table.length ? table[slot] : STALE;
    }

    public Tier1State warm() {
        if (!isPacked()) return this;
        int[] built = new int[1 << bits];
        long[] masks = new long[1 << bits];
        SectionBuild.fusedWithMasks(raw, bits, built, masks);
        int limit = ids.length;
        for (int slot = limit; slot < built.length; slot++) {
            if (built[slot] != 0) return null;
        }
        int freshWrites = probe == null ? writeStamp : probe.wdc$writes();
        int freshRaw = probe == null ? rawStamp : probe.wdc$rawAccesses();
        return new Tier1State(data, nonEmpty, stamp, mode, bits, raw, ids, tokens, uniformId, uniformToken, built, masks, probe, signature, signed, freshWrites, freshRaw);
    }

    public Tier1State cold(int newNonEmpty) {
        if (!isPacked()) return withNonEmpty(newNonEmpty);
        return packed(data, raw, bits, ids, tokens, newNonEmpty, stamp, probe);
    }

    public Tier1State withNonEmpty(int value) {
        if (value == nonEmpty) return this;
        return new Tier1State(data, value, stamp, mode, bits, raw, ids, tokens, uniformId, uniformToken, counts, sliceMasks, probe, signature, signed, writeStamp, rawStamp);
    }

    public Tier1State withPalette(int[] newIds, int[] newTokens) {
        if (!isPacked() || newIds.length != newTokens.length || newIds.length < ids.length) return null;
        return new Tier1State(data, nonEmpty, stamp, mode, bits, raw, newIds, newTokens, uniformId, uniformToken, counts, sliceMasks, probe, signature, signed, writeStamp, rawStamp);
    }

    public Tier1State withTokens(int[] newTokens, int newStamp) {
        if (newTokens.length != tokens.length) return null;
        return new Tier1State(data, nonEmpty, newStamp, mode, bits, raw, ids, newTokens, uniformId, uniformToken, counts, sliceMasks, probe, signature, signed, writeStamp, rawStamp);
    }

    public int verify(Object liveData, int liveNonEmpty) {
        if (liveData != data || liveNonEmpty != nonEmpty) return VERIFY_STRUCTURAL;
        StorageProbe watch = probe;
        if (watch == null) return VERIFY_OK;
        if (watch.wdc$writes() != writeStamp) return VERIFY_WRITES;
        return watch.wdc$rawAccesses() != rawStamp ? VERIFY_RAW_ACCESS : VERIFY_OK;
    }

    public int verifySignature() {
        if (!isPacked()) return VERIFY_OK;
        long current = SectionSignature.of(raw);
        if (!signed) {
            signature = current;
            signed = true;
            return VERIFY_OK;
        }
        return current == signature ? VERIFY_OK : VERIFY_SIGNATURE;
    }

    public boolean countsMatchRaw() {
        if (counts == null || !isPacked()) return true;
        int[] fresh = new int[1 << bits];
        SectionBuild.fused(raw, bits, fresh);
        return Arrays.equals(fresh, counts);
    }

    public boolean slicesCoverRaw() {
        if (sliceMasks == null || !isPacked()) return true;
        int[] freshCounts = new int[1 << bits];
        long[] fresh = new long[1 << bits];
        SectionBuild.fusedWithMasks(raw, bits, freshCounts, fresh);
        for (int slot = 0; slot < fresh.length; slot++) {
            if ((fresh[slot] & ~sliceMasks[slot]) != 0L) return false;
            if (freshCounts[slot] == 0 && sliceMasks[slot] != 0L) return false;
        }
        return true;
    }

    public boolean isSigned() {
        return signed;
    }

    public void resign() {
        if (!isPacked()) return;
        signature = SectionSignature.of(raw);
        signed = true;
    }

    public void acknowledge() {
        StorageProbe watch = probe;
        if (watch == null) return;
        writeStamp = watch.wdc$writes();
        rawStamp = watch.wdc$rawAccesses();
    }

    public boolean hasProbe() {
        return probe != null;
    }

    public boolean applySet(int index, int oldSlot, int newSlot) {
        int[] c = counts;
        if (c == null || !isPacked()) return true;
        if (oldSlot < 0 || newSlot < 0 || oldSlot >= c.length || newSlot >= c.length || c[oldSlot] <= 0) return false;
        c[oldSlot]--;
        c[newSlot]++;
        long[] masks = sliceMasks;
        if (masks != null) {
            masks[newSlot] |= 1L << (index >>> 6);
            if (c[oldSlot] == 0) masks[oldSlot] = 0L;
        }
        if (signed) {
            int word = SectionDecode.wordOf(index, bits);
            int shift = SectionDecode.shiftOf(index, bits);
            long now = raw[word];
            long before = SectionDecode.withCell(now, shift, bits, oldSlot);
            signature += SectionSignature.delta(word, before, now);
        }
        return true;
    }

    public long estimatedBytes() {
        long total = 48L;
        total += 16L + 4L * ids.length;
        total += 16L + 4L * tokens.length;
        if (counts != null && mode != MODE_UNIFORM) total += 16L + 4L * counts.length;
        if (sliceMasks != null) total += 16L + 8L * sliceMasks.length;
        return total;
    }

    @Override
    public String toString() {
        return "Tier1State[mode=" + mode + ", bits=" + bits + ", palette=" + ids.length + ", warm=" + isWarm() + ", counts=" + Arrays.toString(counts == null ? NO_INTS : counts) + "]";
    }
}

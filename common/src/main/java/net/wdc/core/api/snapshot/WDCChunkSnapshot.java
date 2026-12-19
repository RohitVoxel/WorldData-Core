package net.wdc.core.api.snapshot;

import net.wdc.core.api.request.WDCColumn;
import net.wdc.core.api.request.WDCHeightKind;
import net.wdc.core.api.request.WDCHeightmap;
import net.wdc.core.world.storage.ColumnHeights;
import net.wdc.core.world.storage.ColumnSource;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;
import net.wdc.core.world.storage.SizeEstimated;
import net.wdc.core.world.voxel.IntCounts;
import net.wdc.core.world.voxel.TallySink;

import java.util.Arrays;
import java.util.function.IntPredicate;

public final class WDCChunkSnapshot implements SizeEstimated {

    public static final int CELLS = 4096;
    public static final int NULL_STATE = GlobalBlockStateRegistry.NULL_ID;

    private final int chunkX;
    private final int chunkZ;
    private final int minSectionY;
    private final long version;
    private final int airStateId;
    private final Section[] sections;
    private final ColumnHeights heights;
    private volatile ColumnHeights computedHeights;

    public WDCChunkSnapshot(int chunkX, int chunkZ, int minSectionY, long version, int airStateId, Section[] sections, ColumnHeights heights) {
        if (sections == null) throw new IllegalArgumentException("sections must not be null");
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.minSectionY = minSectionY;
        this.version = version;
        this.airStateId = airStateId;
        this.sections = sections.clone();
        this.heights = heights;
    }

    public int chunkX() {
        return chunkX;
    }

    public int chunkZ() {
        return chunkZ;
    }

    public int minSectionY() {
        return minSectionY;
    }

    public int sectionCount() {
        return sections.length;
    }

    public long version() {
        return version;
    }

    public boolean hasSection(int sectionY) {
        int slot = sectionY - minSectionY;
        return slot >= 0 && slot < sections.length && sections[slot] != null;
    }

    public int stateIdAt(int blockX, int blockY, int blockZ) {
        int localX = blockX - (chunkX << 4);
        int localZ = blockZ - (chunkZ << 4);
        if (((localX | localZ) & ~15) != 0) return NULL_STATE;
        return stateIdAtLocal(localX, blockY, localZ);
    }

    public int stateIdAtLocal(int localX, int blockY, int localZ) {
        int slot = (blockY >> 4) - minSectionY;
        if (slot < 0 || slot >= sections.length) return NULL_STATE;
        Section section = sections[slot];
        if (section == null) return airStateId;
        return section.stateIdAt(((blockY & 15) << 8) | (localZ << 4) | localX);
    }

    public int airStateId() {
        return airStateId;
    }

    public boolean sectionMayMatch(int sectionY, IntPredicate test) {
        int slot = sectionY - minSectionY;
        if (slot < 0 || slot >= sections.length) return false;
        Section section = sections[slot];
        if (section == null) return test.test(airStateId);
        return section.mayMatch(test);
    }

    public boolean tallySection(int sectionY, TallySink sink) {
        int slot = sectionY - minSectionY;
        if (slot < 0 || slot >= sections.length) return false;
        Section section = sections[slot];
        if (section == null) sink.add(airStateId, CELLS);
        else section.tally(sink);
        return true;
    }

    public boolean hasHeights() {
        return heights != null;
    }

    public ColumnHeights heightsOrCompute(GlobalBlockStateRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("registry must not be null");
        ColumnHeights own = heights;
        if (own != null && own.matches(registry)) return own;
        ColumnHeights cached = computedHeights;
        if (cached != null && cached.matches(registry)) return cached;
        ColumnHeights built = ColumnHeights.build(new SnapshotColumns(this, registry), registry);
        computedHeights = built;
        return built;
    }

    public int topY(int localX, int localZ, WDCHeightKind kind) {
        return heights == null ? WDCHeightmap.UNKNOWN : heights.get(kind.kindIndex(), (localX << 4) | localZ);
    }

    public WDCHeightmap heightmap() {
        return heights == null ? null : WDCHeightmap.of(heights);
    }

    public WDCColumn column(GlobalBlockStateRegistry registry) {
        return heights == null ? null : WDCColumn.of(heights, registry);
    }

    @Override
    public long estimatedBytes() {
        long bytes = 64L + 8L * sections.length;
        for (Section section : sections) if (section != null) bytes += section.estimatedBytes();
        if (heights != null) bytes += heights.estimatedBytes();
        return bytes;
    }

    private static final class SnapshotColumns implements ColumnSource {
        private final WDCChunkSnapshot chunk;
        private final GlobalBlockStateRegistry registry;
        private final byte[] memo;

        SnapshotColumns(WDCChunkSnapshot chunk, GlobalBlockStateRegistry registry) {
            this.chunk = chunk;
            this.registry = registry;
            this.memo = new byte[Math.max(1, registry.size())];
            Arrays.fill(memo, (byte) -1);
        }

        private int classOfState(int stateId) {
            if (stateId < 0 || stateId >= memo.length) return 0;
            byte known = memo[stateId];
            if (known >= 0) return known;
            int cls = ColumnHeights.classOf(registry.tokenOf(stateId), registry);
            memo[stateId] = (byte) cls;
            return cls;
        }

        @Override
        public int minY() {
            return chunk.minSectionY << 4;
        }

        @Override
        public int sectionCount() {
            return chunk.sections.length;
        }

        @Override
        public int sectionMask(int slot) {
            Section section = chunk.sections[slot];
            if (section == null) return classOfState(chunk.airStateId) & 0xFF;
            int mask = 0;
            for (int i = 0; i < CELLS; i++) mask |= classOfState(section.stateIdAt(i));
            return mask & 0xFF;
        }

        @Override
        public void sectionClasses(int slot, byte[] out) {
            Section section = chunk.sections[slot];
            if (section == null) {
                Arrays.fill(out, 0, CELLS, (byte) classOfState(chunk.airStateId));
                return;
            }
            for (int i = 0; i < CELLS; i++) out[i] = (byte) classOfState(section.stateIdAt(i));
        }

        @Override
        public int classAt(int localX, int y, int localZ) {
            return classOfState(chunk.stateIdAtLocal(localX, y, localZ));
        }
    }

    public static final class Section {

        private final int single;
        private final int bits;
        private final int perLong;
        private final long mask;
        private final long reciprocal;
        private final long[] words;
        private final int[] palette;
        private final int[] dense;

        private Section(int single, int bits, long[] words, int[] palette, int[] dense) {
            this.single = single;
            this.bits = bits;
            this.perLong = bits == 0 ? 0 : 64 / bits;
            this.mask = bits == 0 ? 0L : (1L << bits) - 1L;
            this.reciprocal = bits == 0 ? 0L : (1L << 32) / perLong + 1L;
            this.words = words;
            this.palette = palette;
            this.dense = dense;
        }

        public static Section single(int stateId) {
            return new Section(stateId, 0, null, null, null);
        }

        public static Section packed(int bits, long[] words, int[] palette) {
            if (bits < 1 || bits > 32) throw new IllegalArgumentException("bits must be 1..32");
            if (words == null || palette == null) throw new IllegalArgumentException("words and palette must not be null");
            int perLong = 64 / bits;
            if (words.length != (CELLS + perLong - 1) / perLong) throw new IllegalArgumentException("unexpected packed length " + words.length);
            return new Section(NULL_STATE, bits, words.clone(), palette.clone(), null);
        }

        public static Section dense(int[] stateIds) {
            if (stateIds == null || stateIds.length != CELLS) throw new IllegalArgumentException("dense sections hold exactly " + CELLS + " cells");
            return new Section(NULL_STATE, 0, null, null, stateIds.clone());
        }

        public int stateIdAt(int index) {
            if (dense != null) return dense[index];
            if (words == null) return single;
            int cell = (int) ((index * reciprocal) >>> 32);
            int shift = (index - cell * perLong) * bits;
            int raw = (int) (words[cell] >>> shift & mask);
            return raw < palette.length ? palette[raw] : NULL_STATE;
        }

        public boolean mayMatch(IntPredicate test) {
            if (dense != null) return true;
            if (words == null) return test.test(single);
            for (int id : palette) if (test.test(id)) return true;
            return false;
        }

        public void tally(TallySink sink) {
            if (dense != null) {
                IntCounts counts = new IntCounts();
                for (int id : dense) if (id != NULL_STATE) counts.increment(id);
                int distinct = counts.size();
                int[] ids = new int[distinct];
                int[] amounts = new int[distinct];
                counts.copyTo(ids, amounts);
                for (int i = 0; i < distinct; i++) sink.add(ids[i], amounts[i]);
                return;
            }
            if (words == null) {
                if (single != NULL_STATE) sink.add(single, CELLS);
                return;
            }
            int[] amounts = new int[palette.length];
            for (int index = 0; index < CELLS; index++) {
                int cell = index / perLong;
                int shift = (index - cell * perLong) * bits;
                int raw = (int) (words[cell] >>> shift & mask);
                if (raw < palette.length) amounts[raw]++;
            }
            for (int i = 0; i < palette.length; i++) if (amounts[i] > 0 && palette[i] != NULL_STATE) sink.add(palette[i], amounts[i]);
        }

        public long estimatedBytes() {
            long bytes = 56L;
            if (words != null) bytes += 16L + 8L * words.length + 16L + 4L * palette.length;
            if (dense != null) bytes += 16L + 4L * dense.length;
            return bytes;
        }
    }
}

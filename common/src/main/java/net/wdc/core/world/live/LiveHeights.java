package net.wdc.core.world.live;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.wdc.core.world.section.Tier1State;
import net.wdc.core.world.storage.ColumnHeights;
import net.wdc.core.world.storage.ColumnSource;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;

import java.util.Arrays;

public final class LiveHeights {

    private LiveHeights() {}

    public static ColumnHeights ensure(WDCChunkAttachment owner) {
        if (owner == null || owner.unloaded || owner.sections == null) return null;
        LiveStates states = LiveStates.get();
        ColumnHeights before = owner.columnHeights;
        if (before != null && !owner.heightsDirty) {
            if (owner.heightsStructureTick == owner.now() && before.matches(states.registry())) return before;
            verify(owner);
        }
        ColumnHeights heights = HeightsMaintenance.ensure(owner, states.registry(), () -> new Columns(owner.sections, owner.minSectionY, states));
        if (heights != before) stampAll(owner);
        return heights;
    }

    public static int topY(WDCChunkAttachment owner, int kind, int localX, int localZ) {
        if (owner == null || owner.unloaded) return ColumnHeights.UNKNOWN;
        if (VanillaHeights.serves(owner, kind)) return VanillaHeights.read(owner.chunk, kind, localX, localZ);
        ColumnHeights heights = ensure(owner);
        return heights == null ? ColumnHeights.UNKNOWN : heights.get(kind, (localX << 4) | localZ);
    }

    private static void stampAll(WDCChunkAttachment owner) {
        LevelChunkSection[] sections = owner.sections;
        if (sections == null) return;
        long now = owner.now();
        owner.heightsStructureTick = now;
        for (LevelChunkSection section : sections) {
            WDCSectionAttachment attachment = LiveSection.boundAttachment(section);
            if (attachment != null) stamp(section, attachment);
        }
    }

    private static void stamp(LevelChunkSection section, WDCSectionAttachment attachment) {
        attachment.heightsData = PalettedAccess.dataOf(section.getStates());
        attachment.heightsNonEmpty = LiveSection.nonEmptyOf(section);
        attachment.heightsWrites = LiveSection.writesOf(section, attachment.access());
        attachment.heightsStamped = true;
    }

    private static void verify(WDCChunkAttachment owner) {
        long now = owner.now();
        if (owner.heightsStructureTick == now) return;
        owner.heightsStructureTick = now;
        LevelChunkSection[] sections = owner.sections;
        if (sections == null) return;
        for (LevelChunkSection section : sections) {
            WDCSectionAttachment attachment = LiveSection.boundAttachment(section);
            if (attachment == null) continue;
            if (!attachment.heightsStamped) {
                stamp(section, attachment);
                continue;
            }
            boolean structural = PalettedAccess.dataOf(section.getStates()) != attachment.heightsData
                    || LiveSection.nonEmptyOf(section) != attachment.heightsNonEmpty;
            boolean silent = !structural && LiveSection.writesOf(section, attachment.access()) != attachment.heightsWrites;
            if (structural || silent) {
                LiveSection.tamper(attachment, structural ? Tier1State.VERIFY_STRUCTURAL : Tier1State.VERIFY_WRITES);
                owner.heightsDirty = true;
                attachment.heightsStamped = false;
            }
        }
    }

    public static void onChange(WDCChunkAttachment owner, int sectionY, int x, int y, int z, BlockState oldState, BlockState newState) {
        if (!HeightsMaintenance.isActive(owner)) return;
        LevelChunkSection[] sections = owner.sections;
        if (sections == null) {
            owner.heightsDirty = true;
            return;
        }
        LiveStates states = LiveStates.get();
        GlobalBlockStateRegistry registry = states.registry();
        int oldClass = ColumnHeights.classOf(states.tokenOf(oldState), registry);
        int newClass = ColumnHeights.classOf(states.tokenOf(newState), registry);
        if (oldClass == newClass) return;
        HeightsMaintenance.apply(owner, new Columns(sections, owner.minSectionY, states), registry, x, (sectionY << 4) + y, z, oldClass, newClass);
    }

    static final class Columns implements ColumnSource {

        private static final int ALL_KINDS = (1 << ColumnHeights.KIND_COUNT) - 1;

        private final LevelChunkSection[] sections;
        private final int minSection;
        private final LiveStates states;
        private final GlobalBlockStateRegistry registry;
        private final PalettedAccess view = new PalettedAccess();
        private int[] unpacked;
        private byte[] indexClass;
        private byte[] globalClass;
        private int preparedSlot = -1;

        Columns(LevelChunkSection[] sections, int minSection, LiveStates states) {
            this.sections = sections;
            this.minSection = minSection;
            this.states = states;
            this.registry = states.registry();
        }

        @Override
        public int minY() {
            return minSection << 4;
        }

        @Override
        public int sectionCount() {
            return sections.length;
        }

        private int classOf(BlockState state) {
            return ColumnHeights.classOf(states.tokenOf(state), registry);
        }

        @Override
        public int sectionMask(int slot) {
            LevelChunkSection section = sections[slot];
            if (section == null || section.hasOnlyAir()) return 0;
            preparedSlot = -1;
            int kind = view.refresh(section.getStates());
            if (kind == PalettedAccess.KIND_SINGLE) {
                return classOf(view.valueFor(0));
            }
            if (kind == PalettedAccess.KIND_INDIRECT) {
                int size = view.paletteSize();
                byte[] table = new byte[Math.max(size, 1)];
                int union = 0;
                for (int i = 0; i < size; i++) {
                    int cls = classOf(view.valueFor(i));
                    table[i] = (byte) cls;
                    union |= cls;
                }
                indexClass = table;
                preparedSlot = slot;
                return union;
            }
            return ALL_KINDS;
        }

        @Override
        public void sectionClasses(int slot, byte[] out) {
            LevelChunkSection section = sections[slot];
            if (section == null) {
                Arrays.fill(out, (byte) 0);
                return;
            }
            int kind = view.refresh(section.getStates());
            if (kind == PalettedAccess.KIND_SINGLE) {
                Arrays.fill(out, (byte) classOf(view.valueFor(0)));
                return;
            }
            if (kind == PalettedAccess.KIND_INDIRECT) {
                if (preparedSlot != slot || indexClass == null) prepareIndirect();
                int[] raw = scratch();
                view.unpackRange(0, PalettedAccess.CELLS, raw);
                byte[] table = indexClass;
                for (int i = 0; i < PalettedAccess.CELLS; i++) {
                    int index = raw[i];
                    out[i] = index < table.length ? table[index] : (byte) ALL_KINDS;
                }
                return;
            }
            if (kind == PalettedAccess.KIND_GLOBAL) {
                int[] raw = scratch();
                view.unpackRange(0, PalettedAccess.CELLS, raw);
                for (int i = 0; i < PalettedAccess.CELLS; i++) out[i] = globalClassOf(raw[i]);
                return;
            }
            for (int i = 0; i < PalettedAccess.CELLS; i++) {
                out[i] = (byte) classOf(section.getBlockState(i & 15, i >> 8, (i >> 4) & 15));
            }
        }

        private void prepareIndirect() {
            int size = view.paletteSize();
            byte[] table = new byte[Math.max(size, 1)];
            for (int i = 0; i < size; i++) table[i] = (byte) classOf(view.valueFor(i));
            indexClass = table;
        }

        private int[] scratch() {
            if (unpacked == null) unpacked = new int[PalettedAccess.CELLS];
            return unpacked;
        }

        private byte globalClassOf(int rawId) {
            byte[] table = globalClass;
            if (table == null || rawId >= table.length) {
                int grown = Math.max(rawId + 1, Math.max(Block.BLOCK_STATE_REGISTRY.size(), table == null ? 0 : table.length * 2));
                byte[] bigger = new byte[grown];
                Arrays.fill(bigger, (byte) -1);
                if (table != null) System.arraycopy(table, 0, bigger, 0, table.length);
                globalClass = bigger;
                table = bigger;
            }
            byte cached = table[rawId];
            if (cached >= 0) return cached;
            BlockState state = Block.BLOCK_STATE_REGISTRY.byId(rawId);
            byte cls = state == null ? 0 : (byte) classOf(state);
            table[rawId] = cls;
            return cls;
        }

        @Override
        public int classAt(int localX, int y, int localZ) {
            int slot = (y >> 4) - minSection;
            if (slot < 0 || slot >= sections.length) return 0;
            LevelChunkSection section = sections[slot];
            if (section == null || section.hasOnlyAir()) return 0;
            return classOf(section.getBlockState(localX, y & 15, localZ));
        }
    }
}

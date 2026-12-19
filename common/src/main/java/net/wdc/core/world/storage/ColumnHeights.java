package net.wdc.core.world.storage;

import net.wdc.core.world.material.WDCMaterial;

import java.util.Arrays;

public final class ColumnHeights implements SizeEstimated {

    public static final int UNKNOWN = Integer.MIN_VALUE;
    public static final int KIND_SURFACE = 0;
    public static final int KIND_FLOOR = 1;
    public static final int KIND_NO_LEAVES = 2;
    public static final int KIND_SOLID = 3;
    public static final int KIND_WATER = 4;
    public static final int KIND_MOTION = 5;
    public static final int KIND_COUNT = 6;
    public static final int COLUMNS = 256;

    private static final short NONE = Short.MIN_VALUE;
    private static final int ALL_KINDS = (1 << KIND_COUNT) - 1;
    private static final int CELLS_PER_SECTION = 4096;
    private static final int[] COLUMN_OF_CELL = buildColumnTable();
    private static final byte[] CLASS_BY_MATERIAL = buildClassTable();

    private final short[][] arrays = new short[KIND_COUNT][];
    private final int generation;
    private final int epoch;

    private ColumnHeights(GlobalBlockStateRegistry registry) {
        this(registry == null ? 0 : registry.generation(), registry == null ? 0 : registry.metaEpoch());
    }

    private ColumnHeights(int generation, int epoch) {
        this.generation = generation;
        this.epoch = epoch;
    }

    private static int[] buildColumnTable() {
        int[] table = new int[COLUMNS];
        for (int cell = 0; cell < COLUMNS; cell++) table[cell] = ((cell & 15) << 4) | (cell >> 4);
        return table;
    }

    private static byte[] buildClassTable() {
        WDCMaterial[] materials = WDCMaterial.values();
        byte[] table = new byte[materials.length];
        for (int i = 0; i < materials.length; i++) {
            WDCMaterial material = materials[i];
            int cls = 0;
            if (material != WDCMaterial.AIR) {
                cls |= 1 << KIND_SURFACE;
                if (material == WDCMaterial.WATER) cls |= 1 << KIND_WATER;
                else cls |= 1 << KIND_SOLID;
            }
            table[i] = (byte) cls;
        }
        return table;
    }

    public static int classOf(int token, GlobalBlockStateRegistry registry) {
        int state = token & BlockToken.STATE_ID_MASK;
        if (state == 0 || BlockToken.isAir(token)) return 0;
        int cls = 1 << KIND_SURFACE;
        boolean leaves = false;
        boolean floor;
        int id = state - 1;
        long[] table = registry == null ? null : registry.descriptorTable();
        if (table != null && id < table.length && id < registry.size()) {
            long descriptor = table[id];
            int ordinal = (int) (descriptor & 0xFFFFL);
            int byMaterial = ordinal < CLASS_BY_MATERIAL.length ? CLASS_BY_MATERIAL[ordinal] : 0;
            if (byMaterial == 0) return 0;
            cls = byMaterial;
            leaves = StateDescriptor.hasTag(descriptor, StateTags.LEAVES);
            floor = StateDescriptor.hasTag(descriptor, StateTags.BLOCKS_MOTION);
        } else {
            cls |= 1 << KIND_SOLID;
            floor = (token & BlockToken.FLAG_MOTION_BLOCKING) != 0 && (token & BlockToken.FLAG_HAS_FLUID) == 0;
        }
        if ((token & BlockToken.FLAG_MOTION_BLOCKING) != 0) {
            cls |= 1 << KIND_MOTION;
            if (!leaves) cls |= 1 << KIND_NO_LEAVES;
        }
        if (floor) cls |= 1 << KIND_FLOOR;
        return cls;
    }

    public static ColumnHeights empty(GlobalBlockStateRegistry registry) {
        return new ColumnHeights(registry);
    }

    public static ColumnHeights build(ColumnSource source, GlobalBlockStateRegistry registry) {
        ColumnHeights result = new ColumnHeights(registry);
        short[] data = new short[KIND_COUNT * COLUMNS];
        Arrays.fill(data, NONE);
        int[] unresolved = new int[KIND_COUNT];
        Arrays.fill(unresolved, COLUMNS);
        int pending = ALL_KINDS;
        byte[] cells = null;
        int minY = source.minY();
        for (int slot = source.sectionCount() - 1; slot >= 0 && pending != 0; slot--) {
            int mask = source.sectionMask(slot) & pending;
            if (mask == 0) continue;
            if (cells == null) cells = new byte[CELLS_PER_SECTION];
            source.sectionClasses(slot, cells);
            int baseY = minY + (slot << 4);
            for (int ly = 15; ly >= 0 && mask != 0; ly--) {
                int row = ly << 8;
                for (int cell = 0; cell < COLUMNS; cell++) {
                    int bits = cells[row | cell] & mask;
                    if (bits == 0) continue;
                    int column = COLUMN_OF_CELL[cell];
                    for (int kind = 0; kind < KIND_COUNT; kind++) {
                        if ((bits & (1 << kind)) == 0) continue;
                        int at = (kind << 8) | column;
                        if (data[at] != NONE) continue;
                        data[at] = (short) (baseY + ly);
                        if (--unresolved[kind] == 0) {
                            pending &= ~(1 << kind);
                            mask &= ~(1 << kind);
                        }
                    }
                }
            }
        }
        result.adopt(data);
        return result;
    }

    public void update(ColumnSource source, int localX, int y, int localZ, int oldClass, int newClass) {
        int changed = oldClass ^ newClass;
        if (changed == 0) return;
        int column = (localX << 4) | localZ;
        int minY = source.minY();
        for (int kind = 0; kind < KIND_COUNT; kind++) {
            int bit = 1 << kind;
            if ((changed & bit) == 0) continue;
            int top = get(kind, column);
            if ((newClass & bit) != 0) {
                if (top == UNKNOWN || y > top) set(kind, column, y);
            } else if (top == y) {
                int found = UNKNOWN;
                for (int below = y - 1; below >= minY; below--) {
                    if ((source.classAt(localX, below, localZ) & bit) != 0) {
                        found = below;
                        break;
                    }
                }
                set(kind, column, found);
            }
        }
    }

    public ColumnHeights copy() {
        ColumnHeights clone = new ColumnHeights(generation, epoch);
        for (int kind = 0; kind < KIND_COUNT; kind++) {
            short[] array = arrays[kind];
            if (array == null) continue;
            int earlier = -1;
            for (int other = 0; other < kind; other++) {
                if (arrays[other] == array) {
                    earlier = other;
                    break;
                }
            }
            clone.arrays[kind] = earlier >= 0 ? clone.arrays[earlier] : array.clone();
        }
        return clone;
    }

    public static final short RAW_NONE = NONE;

    public short[] rawArray(int kind) {
        return arrays[kind];
    }

    public boolean hasData(int kind) {
        return arrays[kind] != null;
    }

    private void adopt(short[] data) {
        short[] surface = slice(data, KIND_SURFACE);
        arrays[KIND_SURFACE] = surface;
        for (int kind = 1; kind < KIND_COUNT; kind++) {
            short[] candidate = slice(data, kind);
            if (candidate == null) continue;
            arrays[kind] = kind != KIND_WATER && surface != null && Arrays.equals(candidate, surface) ? surface : candidate;
        }
    }

    private static short[] slice(short[] data, int kind) {
        int from = kind << 8;
        boolean any = false;
        for (int i = from; i < from + COLUMNS; i++) {
            if (data[i] != NONE) {
                any = true;
                break;
            }
        }
        return any ? Arrays.copyOfRange(data, from, from + COLUMNS) : null;
    }

    public boolean matches(GlobalBlockStateRegistry registry) {
        return registry != null && registry.generation() == generation && registry.metaEpoch() == epoch;
    }

    public int get(int kind, int column) {
        short[] array = arrays[kind];
        if (array == null) return UNKNOWN;
        short value = array[column];
        return value == NONE ? UNKNOWN : value;
    }

    void set(int kind, int column, int y) {
        short value = y == UNKNOWN ? NONE : (short) y;
        short[] array = arrays[kind];
        if (array == null) {
            if (value == NONE) return;
            array = new short[COLUMNS];
            Arrays.fill(array, NONE);
            arrays[kind] = array;
        } else if (array[column] == value) {
            return;
        } else if (kind == KIND_SURFACE) {
            for (int other = 1; other < KIND_COUNT; other++) {
                if (arrays[other] == array) arrays[other] = array.clone();
            }
        } else if (array == arrays[KIND_SURFACE]) {
            array = array.clone();
            arrays[kind] = array;
        }
        array[column] = value;
    }

    @Override
    public long estimatedBytes() {
        long bytes = 48L + 16L + 8L * KIND_COUNT;
        for (int kind = 0; kind < KIND_COUNT; kind++) {
            short[] array = arrays[kind];
            if (array == null) continue;
            boolean shared = false;
            for (int earlier = 0; earlier < kind; earlier++) {
                if (arrays[earlier] == array) {
                    shared = true;
                    break;
                }
            }
            if (!shared) bytes += 16L + 2L * array.length;
        }
        return bytes;
    }
}

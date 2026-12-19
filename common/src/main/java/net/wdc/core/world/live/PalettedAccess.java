package net.wdc.core.world.live;

import net.minecraft.util.BitStorage;
import net.minecraft.util.SimpleBitStorage;
import net.minecraft.util.ZeroBitStorage;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.GlobalPalette;
import net.minecraft.world.level.chunk.SingleValuePalette;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.wdc.core.world.section.StorageProbe;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.RecordComponent;

public final class PalettedAccess {

    public static final int KIND_NONE = 0;
    public static final int KIND_SINGLE = 1;
    public static final int KIND_INDIRECT = 2;
    public static final int KIND_GLOBAL = 3;
    public static final int KIND_FALLBACK = 4;
    public static final int CELLS = 4096;
    public static final int INDIRECT_MAX_BITS = 8;

    private static final Logger LOGGER = LoggerFactory.getLogger("WorldData/Palette");
    private static volatile boolean enabled = !"false".equalsIgnoreCase(System.getProperty("worlddata.rawPalette"));
    private static volatile boolean failureLogged;

    private static final class Binding {
        static final MethodHandle DATA;
        static final MethodHandle STORAGE;
        static final MethodHandle PALETTE;
        static final boolean CAPABLE;

        static {
            MethodHandle data = null;
            MethodHandle storage = null;
            MethodHandle palette = null;
            try {
                Field dataField = findDataField();
                if (dataField != null) {
                    Class<?> dataType = dataField.getType();
                    MethodHandles.Lookup containerLookup = MethodHandles.privateLookupIn(PalettedContainer.class, MethodHandles.lookup());
                    MethodHandles.Lookup dataLookup = MethodHandles.privateLookupIn(dataType, MethodHandles.lookup());
                    data = containerLookup.unreflectGetter(dataField).asType(MethodType.methodType(Object.class, Object.class));
                    for (RecordComponent component : dataType.getRecordComponents()) {
                        if (component.getType() == BitStorage.class) {
                            storage = dataLookup.unreflect(component.getAccessor()).asType(MethodType.methodType(BitStorage.class, Object.class));
                        } else if (component.getType() == Palette.class) {
                            palette = dataLookup.unreflect(component.getAccessor()).asType(MethodType.methodType(Palette.class, Object.class));
                        }
                    }
                }
            } catch (Throwable failure) {
                data = null;
                storage = null;
                palette = null;
                LOGGER.warn("Raw palette access unavailable, using per-block reads: {}", failure.toString());
            }
            DATA = data;
            STORAGE = storage;
            PALETTE = palette;
            CAPABLE = data != null && storage != null && palette != null;
            if (!CAPABLE) LOGGER.info("Raw palette access is not active; scans use the compatible per-block path");
        }

        private static Field findDataField() {
            for (Field field : PalettedContainer.class.getDeclaredFields()) {
                Class<?> type = field.getType();
                if (!type.isRecord()) continue;
                boolean hasStorage = false;
                boolean hasPalette = false;
                for (RecordComponent component : type.getRecordComponents()) {
                    if (component.getType() == BitStorage.class) hasStorage = true;
                    if (component.getType() == Palette.class) hasPalette = true;
                }
                if (hasStorage && hasPalette) return field;
            }
            return null;
        }
    }

    private static boolean capable() {
        return Binding.CAPABLE;
    }

    private static Object rawData(PalettedContainer<?> container) throws Throwable {
        return (Object) Binding.DATA.invokeExact((Object) container);
    }

    private static BitStorage storageOf(Object data) throws Throwable {
        return (BitStorage) Binding.STORAGE.invokeExact(data);
    }

    private static Palette<?> paletteOf(Object data) throws Throwable {
        return (Palette<?>) Binding.PALETTE.invokeExact(data);
    }

    public static void noteFailure(Throwable failure) {
        if (failureLogged) return;
        failureLogged = true;
        LOGGER.warn("Raw palette read failed once, the affected sections use the compatible per-block path: {}", failure.toString());
    }

    private PalettedContainer<BlockState> container;
    private Object data;
    private int kind = KIND_NONE;
    private int bits;
    private long[] raw;
    private int perLong;
    private long mask;
    private Palette<BlockState> palette;
    private StorageProbe probe;

    public static boolean isAvailable() {
        return capable() && enabled;
    }

    public static void setEnabled(boolean value) {
        enabled = value;
    }

    public static Object dataOf(PalettedContainer<?> container) {
        if (container == null || !Binding.CAPABLE || !enabled) return null;
        try {
            return (Object) Binding.DATA.invokeExact((Object) container);
        } catch (Throwable failure) {
            noteFailure(failure);
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    public int refresh(PalettedContainer<BlockState> source) {
        if (!enabled || source == null || !Binding.CAPABLE) {
            container = source;
            data = null;
            clearViews();
            kind = KIND_FALLBACK;
            return kind;
        }
        Object current;
        try {
            current = rawData(source);
        } catch (Throwable failure) {
            noteFailure(failure);
            container = source;
            data = null;
            clearViews();
            kind = KIND_FALLBACK;
            return kind;
        }
        if (current == data && source == container && kind != KIND_NONE) return kind;
        container = source;
        data = current;
        clearViews();
        try {
            BitStorage storage = storageOf(current);
            palette = (Palette<BlockState>) paletteOf(current);
            bits = storage.getBits();
            if (storage instanceof ZeroBitStorage || bits == 0) {
                if (palette instanceof SingleValuePalette) {
                    kind = KIND_SINGLE;
                    bits = 0;
                } else {
                    kind = KIND_FALLBACK;
                }
                return kind;
            }
            if (!(storage instanceof SimpleBitStorage)) {
                kind = KIND_FALLBACK;
                return kind;
            }
            perLong = 64 / bits;
            mask = (1L << bits) - 1L;
            StorageProbe watch = storage instanceof StorageProbe found ? found : null;
            long[] words = watch != null ? watch.wdc$words() : storage.getRaw();
            if (perLong < 1 || words == null || words.length != (CELLS + perLong - 1) / perLong) {
                kind = KIND_FALLBACK;
                return kind;
            }
            raw = words;
            probe = watch;
            if (palette instanceof GlobalPalette) kind = KIND_GLOBAL;
            else if (bits <= INDIRECT_MAX_BITS && palette != null && !(palette instanceof SingleValuePalette)) kind = KIND_INDIRECT;
            else kind = KIND_FALLBACK;
            return kind;
        } catch (Throwable failure) {
            noteFailure(failure);
            clearViews();
            kind = KIND_FALLBACK;
            return kind;
        }
    }

    private void clearViews() {
        raw = null;
        probe = null;
        palette = null;
        bits = 0;
        perLong = 0;
        mask = 0L;
    }

    public int kind() {
        return kind;
    }

    public int bits() {
        return bits;
    }

    public Object data() {
        return data;
    }

    public int paletteSize() {
        return kind == KIND_SINGLE ? 1 : palette == null ? 0 : palette.getSize();
    }

    public BlockState valueFor(int index) {
        return palette.valueFor(index);
    }

    public int indexOf(Object state) {
        if (palette == null) return -1;
        int size = palette.getSize();
        for (int i = 0; i < size; i++) {
            if (palette.valueFor(i) == state) return i;
        }
        return -1;
    }

    public long[] rawWords() {
        return raw;
    }

    public StorageProbe probe() {
        return probe;
    }

    public int rawAt(int index) {
        int cell = index / perLong;
        int shift = (index - cell * perLong) * bits;
        return (int) (raw[cell] >>> shift & mask);
    }

    public void unpackRange(int start, int length, int[] out) {
        int cell = start / perLong;
        int slot = start - cell * perLong;
        long word = raw[cell] >>> (slot * bits);
        for (int i = 0; i < length; i++) {
            out[i] = (int) (word & mask);
            if (++slot == perLong) {
                slot = 0;
                cell++;
                word = cell < raw.length ? raw[cell] : 0L;
            } else {
                word >>>= bits;
            }
        }
    }

    public void countInto(int[] counts) {
        long[] words = raw;
        int per = perLong;
        int width = bits;
        long field = mask;
        int remaining = CELLS;
        for (int cell = 0; cell < words.length && remaining > 0; cell++) {
            long word = words[cell];
            int take = Math.min(per, remaining);
            for (int i = 0; i < take; i++) {
                counts[(int) (word & field)]++;
                word >>>= width;
            }
            remaining -= take;
        }
    }

    public PalettedContainer<BlockState> container() {
        return container;
    }
}

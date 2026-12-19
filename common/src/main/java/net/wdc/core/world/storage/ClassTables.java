package net.wdc.core.world.storage;

import net.wdc.core.api.navigation.PathClass;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;

public final class ClassTables {

    public static final int SHAPE_EMPTY = 1;
    public static final int SHAPE_FULL_CUBE = 2;
    public static final int SHAPE_PARTIAL = 3;
    public static final int SHAPE_DYNAMIC = 4;
    public static final int SHAPE_MASK = 7;
    public static final int SHAPE_LARGE = 8;

    public static final int SUPPORT_NORMAL = 0;
    public static final int SUPPORT_ICE = 1;
    public static final int SUPPORT_SLIME = 2;
    public static final int SUPPORT_HONEY = 3;
    public static final int SUPPORT_SOUL_SAND = 4;
    public static final int SUPPORT_MAGMA = 5;

    public static final float NO_RESISTANCE = -1.0F;
    public static final int PATH_UNKNOWN = 0;

    public record Row(int shape, int path, float blast, int support) {

        public static final Row UNKNOWN = new Row(SHAPE_EMPTY, PATH_UNKNOWN, NO_RESISTANCE, SUPPORT_NORMAL);

        public Row {
            if ((shape & SHAPE_MASK) < SHAPE_EMPTY || (shape & SHAPE_MASK) > SHAPE_DYNAMIC) throw new IllegalArgumentException("shape class out of range: " + shape);
            if (path < 0 || path > 127) throw new IllegalArgumentException("path class out of range: " + path);
            if (support < 0 || support > 127) throw new IllegalArgumentException("support class out of range: " + support);
        }
    }

    @FunctionalInterface
    public interface Computer {
        Row compute(int stateId);
    }

    private static final VarHandle SHAPE_CELL = MethodHandles.arrayElementVarHandle(byte[].class);

    private static final class Rows {
        final byte[] shape;
        final byte[] path;
        final byte[] support;
        final float[] blast;

        Rows(int capacity) {
            shape = new byte[capacity];
            path = new byte[capacity];
            support = new byte[capacity];
            blast = new float[capacity];
        }

        Rows grown(int capacity) {
            Rows next = new Rows(capacity);
            System.arraycopy(shape, 0, next.shape, 0, shape.length);
            System.arraycopy(path, 0, next.path, 0, path.length);
            System.arraycopy(support, 0, next.support, 0, support.length);
            System.arraycopy(blast, 0, next.blast, 0, blast.length);
            return next;
        }
    }

    private final GlobalBlockStateRegistry registry;
    private volatile Rows rows = new Rows(256);
    private volatile int epoch;

    public ClassTables(GlobalBlockStateRegistry registry) {
        if (registry == null) throw new IllegalArgumentException("registry must not be null");
        this.registry = registry;
    }

    public int epoch() {
        return epoch;
    }

    public synchronized void invalidate() {
        epoch++;
        rows = new Rows(Math.max(256, rows.shape.length));
    }

    public int computedCount() {
        Rows local = rows;
        int count = 0;
        for (byte b : local.shape) if (b != 0) count++;
        return count;
    }

    public int shape(int stateId) {
        if (stateId < 0 || stateId >= registry.size()) return SHAPE_EMPTY;
        Rows local = rows;
        if (stateId < local.shape.length) {
            int value = (byte) SHAPE_CELL.getAcquire(local.shape, stateId);
            if (value != 0) return value;
        }
        return fill(stateId).shape;
    }

    public int path(int stateId) {
        if (stateId < 0 || stateId >= registry.size()) return PATH_UNKNOWN;
        Rows local = rows;
        if (stateId < local.shape.length && (byte) SHAPE_CELL.getAcquire(local.shape, stateId) != 0) return local.path[stateId];
        return fill(stateId).path;
    }

    public float blast(int stateId) {
        if (stateId < 0 || stateId >= registry.size()) return NO_RESISTANCE;
        Rows local = rows;
        if (stateId < local.shape.length && (byte) SHAPE_CELL.getAcquire(local.shape, stateId) != 0) return local.blast[stateId];
        return fill(stateId).blastValue;
    }

    public int support(int stateId) {
        if (stateId < 0 || stateId >= registry.size()) return SUPPORT_NORMAL;
        Rows local = rows;
        if (stateId < local.shape.length && (byte) SHAPE_CELL.getAcquire(local.shape, stateId) != 0) return local.support[stateId];
        return fill(stateId).support;
    }

    private static final class Filled {
        final int shape;
        final int path;
        final float blastValue;
        final int support;

        Filled(Row row) {
            this.shape = row.shape();
            this.path = row.path();
            this.blastValue = row.blast();
            this.support = row.support();
        }
    }

    private Filled fill(int stateId) {
        int startEpoch = epoch;
        Row row = registry.computeClassRow(stateId);
        Filled filled = new Filled(row);
        synchronized (this) {
            if (epoch != startEpoch) return filled;
            Rows local = rows;
            if (stateId >= local.shape.length) {
                local = local.grown(Math.max(stateId + 1, local.shape.length * 2));
                rows = local;
            }
            local.path[stateId] = (byte) row.path();
            local.support[stateId] = (byte) row.support();
            local.blast[stateId] = row.blast();
            SHAPE_CELL.setRelease(local.shape, stateId, (byte) row.shape());
        }
        return filled;
    }

    public static Row fallbackRow(GlobalBlockStateRegistry registry, int stateId) {
        if (stateId < 0 || stateId >= registry.size()) return Row.UNKNOWN;
        int tags = registry.tagMaskOf(stateId);
        boolean air = BlockToken.isAir(registry.tokenOf(stateId));
        boolean fluid = registry.fluidInfoOf(stateId).present();
        int shape = !air && !fluid && (tags & StateTags.BLOCKS_MOTION) != 0 ? SHAPE_FULL_CUBE : SHAPE_EMPTY;
        float blast = air && !fluid ? NO_RESISTANCE : fluid ? 100.0F : 0.0F;
        int path = air ? PathClass.OPEN : PathClass.BLOCKED;
        if (fluid) {
            path = switch (registry.fluidInfoOf(stateId).kind()) {
                case WATER -> PathClass.WATER;
                case LAVA -> PathClass.LAVA;
                default -> PathClass.BLOCKED;
            };
        } else if (!air && shape == SHAPE_EMPTY) path = PathClass.OPEN;
        return new Row(shape, path, blast, SUPPORT_NORMAL);
    }
}

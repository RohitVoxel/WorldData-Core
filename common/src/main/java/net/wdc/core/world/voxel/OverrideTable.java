package net.wdc.core.world.voxel;

import net.wdc.core.api.acoustics.MaterialWeights;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;

public final class OverrideTable {

    public static final int NONE = -1;
    public static final int NO_OVERRIDE = Integer.MIN_VALUE;

    private static final byte ABSENT = 1;
    private static final byte TRANSPARENT = 2;
    private static final byte BASE = 3;

    @FunctionalInterface
    public interface TagTest {
        boolean contains(int stateId, String tagId);
    }

    private static final class Slots {
        final int epoch;
        volatile byte[] values;

        Slots(int epoch, int capacity) {
            this.epoch = epoch;
            this.values = new byte[capacity];
        }
    }

    private final Map<String, Integer> blocks;
    private final String[] tagIds;
    private final int[] tagBuckets;
    private final IntFunction<String> blockIdOf;
    private final TagTest tagTest;
    private final IntSupplier epoch;
    private volatile Slots slots;

    public OverrideTable(Map<String, Integer> blocks, Map<String, Integer> tags, IntFunction<String> blockIdOf, TagTest tagTest, IntSupplier epoch) {
        if (blocks == null || tags == null || blockIdOf == null || tagTest == null || epoch == null) throw new IllegalArgumentException("arguments must not be null");
        Map<String, Integer> blockCopy = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : blocks.entrySet()) {
            requireBucket(entry.getValue());
            blockCopy.put(entry.getKey(), entry.getValue());
        }
        this.blocks = blockCopy;
        this.tagIds = new String[tags.size()];
        this.tagBuckets = new int[tags.size()];
        int i = 0;
        for (Map.Entry<String, Integer> entry : tags.entrySet()) {
            requireBucket(entry.getValue());
            tagIds[i] = entry.getKey();
            tagBuckets[i++] = entry.getValue();
        }
        this.blockIdOf = blockIdOf;
        this.tagTest = tagTest;
        this.epoch = epoch;
        this.slots = new Slots(tagIds.length == 0 ? 0 : epoch.getAsInt(), 256);
    }

    public static boolean validBucket(int bucket) {
        return bucket == NONE || (bucket >= 0 && bucket < MaterialWeights.CLASSES);
    }

    public static void requireBucket(int bucket) {
        if (!validBucket(bucket)) throw new IllegalArgumentException("Unknown acoustic material bucket: " + bucket);
    }

    public boolean isEmpty() {
        return blocks.isEmpty() && tagIds.length == 0;
    }

    public void clear() {
        slots = new Slots(tagIds.length == 0 ? 0 : epoch.getAsInt(), 256);
    }

    public int bucketOf(int stateId) {
        if (stateId < 0) return NO_OVERRIDE;
        Slots current = slots;
        if (tagIds.length != 0) {
            int now = epoch.getAsInt();
            if (current.epoch != now) current = renew(now);
        }
        byte[] values = current.values;
        if (stateId < values.length) {
            byte stored = values[stateId];
            if (stored != 0) return decode(stored);
        }
        int bucket = resolve(stateId);
        store(current, stateId, bucket);
        return bucket;
    }

    private Slots renew(int now) {
        synchronized (this) {
            Slots current = slots;
            if (current.epoch == now) return current;
            Slots next = new Slots(now, Math.max(256, current.values.length));
            slots = next;
            return next;
        }
    }

    private void store(Slots target, int stateId, int bucket) {
        synchronized (this) {
            if (slots != target) return;
            byte[] values = target.values;
            if (stateId >= values.length) {
                values = Arrays.copyOf(values, Math.max(stateId + 1, values.length * 2));
                target.values = values;
            }
            values[stateId] = encode(bucket);
        }
    }

    private int resolve(int stateId) {
        String blockId = blockIdOf.apply(stateId);
        if (blockId != null) {
            Integer exact = blocks.get(blockId);
            if (exact != null) return exact;
        }
        for (int i = 0; i < tagIds.length; i++) {
            if (tagTest.contains(stateId, tagIds[i])) return tagBuckets[i];
        }
        return NO_OVERRIDE;
    }

    private static byte encode(int bucket) {
        if (bucket == NO_OVERRIDE) return ABSENT;
        if (bucket == NONE) return TRANSPARENT;
        return (byte) (BASE + bucket);
    }

    private static int decode(byte stored) {
        if (stored == ABSENT) return NO_OVERRIDE;
        if (stored == TRANSPARENT) return NONE;
        return stored - BASE;
    }
}

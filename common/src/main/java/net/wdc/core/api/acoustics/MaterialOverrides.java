package net.wdc.core.api.acoustics;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.wdc.core.world.live.TagEpochs;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;
import net.wdc.core.api.request.WDCSide;
import net.wdc.core.world.voxel.OverrideTable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;

public final class MaterialOverrides {

    public static final int NONE = OverrideTable.NONE;

    private static final IntSupplier TAG_EPOCH = () -> TagEpochs.epoch(WDCSide.SERVER) + TagEpochs.epoch(WDCSide.CLIENT);

    private record Bound(GlobalBlockStateRegistry registry, OverrideTable table) {}

    private final Map<String, Integer> blocks;
    private final Map<String, Integer> tags;
    private final List<TagKey<Block>> tagKeys;
    private final Map<Block, Integer> byBlock = new ConcurrentHashMap<>();
    private volatile int byBlockEpoch;
    private volatile Bound bound;

    private MaterialOverrides(Map<String, Integer> blocks, Map<String, Integer> tags) {
        this.blocks = Collections.unmodifiableMap(new LinkedHashMap<>(blocks));
        this.tags = Collections.unmodifiableMap(new LinkedHashMap<>(tags));
        List<TagKey<Block>> keys = new ArrayList<>(tags.size());
        for (String tag : tags.keySet()) keys.add(TagKey.create(Registries.BLOCK, ResourceLocation.tryParse(tag)));
        this.tagKeys = Collections.unmodifiableList(keys);
    }

    public static Builder builder() {
        return new Builder();
    }

    public boolean isEmpty() {
        return blocks.isEmpty() && tags.isEmpty();
    }

    public int blockCount() {
        return blocks.size();
    }

    public int tagCount() {
        return tags.size();
    }

    public int bucketFor(BlockState state, int fallbackBucket) {
        if (state == null || isEmpty()) return fallbackBucket;
        int now = TAG_EPOCH.getAsInt();
        if (byBlockEpoch != now) {
            byBlock.clear();
            byBlockEpoch = now;
        }
        Block block = state.getBlock();
        Integer cached = byBlock.get(block);
        if (cached == null) {
            cached = resolve(block, state);
            byBlock.put(block, cached);
        }
        return cached == OverrideTable.NO_OVERRIDE ? fallbackBucket : cached;
    }

    public void invalidateCache() {
        byBlock.clear();
        bound = null;
    }

    private int resolve(Block block, BlockState state) {
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        if (id != null) {
            Integer exact = blocks.get(id.toString());
            if (exact != null) return exact;
        }
        int index = 0;
        for (Integer bucket : tags.values()) {
            if (state.is(tagKeys.get(index++))) return bucket;
        }
        return OverrideTable.NO_OVERRIDE;
    }

    public OverrideTable table(GlobalBlockStateRegistry registry, OverrideTable.TagTest tagTest) {
        Bound local = bound;
        if (local != null && local.registry() == registry) return local.table();
        OverrideTable table = new OverrideTable(blocks, tags, id -> id >= registry.size() ? null : registry.keyOf(id).blockId(), tagTest, TAG_EPOCH);
        bound = new Bound(registry, table);
        return table;
    }

    public static final class Builder {

        private final Map<String, Integer> blocks = new LinkedHashMap<>();
        private final Map<String, Integer> tags = new LinkedHashMap<>();

        private Builder() {}

        public Builder block(ResourceLocation blockId, int bucket) {
            OverrideTable.requireBucket(bucket);
            if (blockId != null) blocks.put(blockId.toString(), bucket);
            return this;
        }

        public Builder block(Block block, int bucket) {
            OverrideTable.requireBucket(bucket);
            if (block != null) {
                ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
                if (id != null) blocks.put(id.toString(), bucket);
            }
            return this;
        }

        public Builder tag(TagKey<Block> tag, int bucket) {
            OverrideTable.requireBucket(bucket);
            if (tag != null) tags.put(tag.location().toString(), bucket);
            return this;
        }

        public Builder tag(ResourceLocation tagId, int bucket) {
            OverrideTable.requireBucket(bucket);
            if (tagId != null) tags.put(tagId.toString(), bucket);
            return this;
        }

        public Builder parse(String key, int bucket) {
            OverrideTable.requireBucket(bucket);
            if (key == null || key.isBlank()) return this;
            String trimmed = key.trim();
            boolean isTag = trimmed.startsWith("#");
            ResourceLocation id = ResourceLocation.tryParse(isTag ? trimmed.substring(1) : trimmed);
            if (id == null) return this;
            if (isTag) tags.put(id.toString(), bucket);
            else blocks.put(id.toString(), bucket);
            return this;
        }

        public MaterialOverrides build() {
            return new MaterialOverrides(blocks, tags);
        }
    }
}

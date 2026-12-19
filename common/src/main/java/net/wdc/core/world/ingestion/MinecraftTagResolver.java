package net.wdc.core.world.ingestion;

import net.wdc.core.api.request.WDCSide;
import net.wdc.core.world.live.TagResolver;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

import java.util.concurrent.ConcurrentHashMap;

public final class MinecraftTagResolver implements TagResolver {

    private final ConcurrentHashMap<String, TagKey<Block>> tags = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Block> blocks = new ConcurrentHashMap<>();

    @Override
    public boolean ready() {
        return GameBootstrap.isReady();
    }

    @Override
    public boolean contains(String tagId, String blockId, WDCSide side) {
        if (!GameBootstrap.isReady()) return false;
        TagKey<Block> tag = tags.get(tagId);
        if (tag == null) {
            ResourceLocation id = ResourceLocation.tryParse(tagId);
            if (id == null) return false;
            tag = TagKey.create(Registries.BLOCK, id);
            tags.put(tagId, tag);
        }
        Block block = blocks.get(blockId);
        if (block == null) {
            ResourceLocation id = ResourceLocation.tryParse(blockId);
            if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) return false;
            block = BuiltInRegistries.BLOCK.get(id);
            blocks.put(blockId, block);
        }
        return block.builtInRegistryHolder().is(tag);
    }
}

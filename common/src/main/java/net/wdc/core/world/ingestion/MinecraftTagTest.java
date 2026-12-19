package net.wdc.core.world.ingestion;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.state.BlockState;
import net.wdc.core.world.live.LiveStates;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;
import net.wdc.core.world.voxel.OverrideTable;

public final class MinecraftTagTest implements OverrideTable.TagTest {

    public static final MinecraftTagTest INSTANCE = new MinecraftTagTest();

    private MinecraftTagTest() {}

    @Override
    public boolean contains(int stateId, String tagId) {
        GlobalBlockStateRegistry registry = LiveStates.get().registry();
        if (stateId < 0 || stateId >= registry.size()) return false;
        ResourceLocation location = ResourceLocation.tryParse(tagId);
        if (location == null) return false;
        BlockState state = MinecraftStateMeta.stateOf(registry.keyOf(stateId));
        return state != null && state.is(TagKey.create(Registries.BLOCK, location));
    }
}

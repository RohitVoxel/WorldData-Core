package net.wdc.core.world.live;

import net.wdc.core.world.ingestion.BlockStateInterner;
import net.wdc.core.world.ingestion.MinecraftStateMeta;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;
import net.wdc.core.world.storage.GlobalBlockStateRegistryProvider;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Arrays;

public final class LiveStates {

    private static volatile LiveStates instance;

    private final GlobalBlockStateRegistry registry;
    private final BlockStateInterner interner;
    private volatile int[] vanillaToCore = new int[0];

    private LiveStates(GlobalBlockStateRegistry registry) {
        this.registry = registry;
        this.interner = new BlockStateInterner(registry);
        MinecraftStateMeta.install(registry);
    }

    public static LiveStates get() {
        GlobalBlockStateRegistry current = GlobalBlockStateRegistryProvider.getOrCreate();
        LiveStates local = instance;
        if (local != null && local.registry == current) return local;
        synchronized (LiveStates.class) {
            local = instance;
            if (local == null || local.registry != current) {
                local = new LiveStates(current);
                instance = local;
            }
            return local;
        }
    }

    public static void reset() {
        instance = null;
    }

    public GlobalBlockStateRegistry registry() {
        return registry;
    }

    public int stamp() {
        return registry.generation() * 65599 + registry.tokenEpoch();
    }

    public int idOf(BlockState state) {
        return interner.idOf(state);
    }

    public int tokenOf(BlockState state) {
        return interner.tokenOf(state);
    }

    public int idOfVanilla(int rawId) {
        int[] table = vanillaToCore;
        if (rawId >= 0 && rawId < table.length) {
            int cached = table[rawId];
            if (cached >= 0) return cached;
        }
        return resolveVanilla(rawId);
    }

    private synchronized int resolveVanilla(int rawId) {
        BlockState state = Block.BLOCK_STATE_REGISTRY.byId(rawId);
        if (state == null) return GlobalBlockStateRegistry.NULL_ID;
        int id = interner.idOf(state);
        int[] table = vanillaToCore;
        if (rawId >= table.length) {
            int grown = Math.max(rawId + 1, Math.max(Block.BLOCK_STATE_REGISTRY.size(), table.length * 2));
            int[] bigger = Arrays.copyOf(table, grown);
            Arrays.fill(bigger, table.length, grown, -1);
            vanillaToCore = bigger;
            table = bigger;
        }
        table[rawId] = id;
        return id;
    }
}

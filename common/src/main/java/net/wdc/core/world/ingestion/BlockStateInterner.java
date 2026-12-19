package net.wdc.core.world.ingestion;

import net.wdc.core.world.material.LiveMaterialResolver;
import net.wdc.core.world.storage.BlockStateKey;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;
import net.wdc.core.world.storage.StateMeta;
import net.minecraft.world.level.block.state.BlockState;

import java.util.concurrent.ConcurrentHashMap;

public final class BlockStateInterner {

    private final ConcurrentHashMap<BlockState, Integer> fallback = new ConcurrentHashMap<>();
    private final GlobalBlockStateRegistry registry;
    private final boolean useHolder;
    private static volatile boolean holderSeen;

    public static boolean holderPathSeen() {
        return holderSeen;
    }

    public BlockStateInterner(GlobalBlockStateRegistry registry) {
        this(registry, null);
    }

    public BlockStateInterner(GlobalBlockStateRegistry registry, LiveMaterialResolver liveResolver) {
        this(registry, liveResolver, !"false".equalsIgnoreCase(System.getProperty("worlddata.tokenHolder")));
    }

    public BlockStateInterner(GlobalBlockStateRegistry registry, LiveMaterialResolver liveResolver, boolean useHolder) {
        this.registry = registry;
        this.useHolder = useHolder;
    }

    public boolean usesHolder(BlockState state) {
        return useHolder && state instanceof WDCTokenHolder;
    }

    private int stamp() {
        return registry.generation() * 65599 + registry.tokenEpoch();
    }

    public int tokenOf(BlockState state) {
        if (useHolder && state instanceof WDCTokenHolder holder) {
            if (!holderSeen) holderSeen = true;
            long packed = holder.wdc$packed();
            int stamp = stamp();
            if ((int) (packed >>> 32) == stamp) return (int) packed;
            int token = registry.tokenOf(register(state));
            holder.wdc$setPacked(((long) stamp << 32) | (token & 0xFFFFFFFFL));
            return token;
        }
        return registry.tokenOf(idOf(state));
    }

    public int idOf(BlockState state) {
        if (useHolder && state instanceof WDCTokenHolder) return registry.exactIdOf(tokenOf(state));
        Integer cached = fallback.get(state);
        if (cached != null) return cached;
        int id = register(state);
        fallback.put(state, id);
        return id;
    }

    private int register(BlockState state) {
        BlockStateKey key = BlockStateSnapshots.keyOf(state);
        int existing = registry.findId(key);
        if (existing != GlobalBlockStateRegistry.NULL_ID) return existing;
        StateMeta meta = MinecraftStateMeta.describe(state, key);
        int id = registry.registerOrGet(key, meta);
        if (!registry.hasFluidInfo(id)) registry.setFluidInfoOf(id, meta.fluid());
        if (registry.materialOf(id) == null) registry.setMaterialOf(id, meta.material());
        return id;
    }

    public void clear() {
        fallback.clear();
    }
}

package net.wdc.core.api.internal;

import net.wdc.core.world.live.LevelSource;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.function.Supplier;

public final class ServerLevelSource implements LevelSource {

    private final Supplier<MinecraftServer> serverSupplier;

    public ServerLevelSource(Supplier<MinecraftServer> serverSupplier) {
        if (serverSupplier == null) throw new IllegalArgumentException("serverSupplier must not be null");
        this.serverSupplier = serverSupplier;
    }

    @Override
    public boolean isClient() {
        return false;
    }

    @Override
    public boolean hasLevels() {
        return serverSupplier.get() != null;
    }

    @Override
    public boolean onOwningThread() {
        return serverSupplier.get() != null && WorldAuthority.isServerThread();
    }

    @Override
    public Level levelOf(String dimensionId) {
        MinecraftServer server = serverSupplier.get();
        if (server == null) return null;
        ResourceKey<Level> key;
        try {
            key = DimensionIds.keyOf(dimensionId);
        } catch (RuntimeException invalid) {
            return null;
        }
        return server.getLevel(key);
    }

    @Override
    public void execute(Runnable task) {
        MinecraftServer server = serverSupplier.get();
        if (server == null) throw new IllegalStateException("No running server to schedule on");
        server.execute(task);
    }

    @Override
    public LevelChunk chunkNow(Level level, int chunkX, int chunkZ) {
        return level instanceof ServerLevel serverLevel ? serverLevel.getChunkSource().getChunkNow(chunkX, chunkZ) : null;
    }
}

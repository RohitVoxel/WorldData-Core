package net.wdc.core.world.live;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.concurrent.Executor;

public final class LiveLevels {

    private static volatile LevelSource server;
    private static volatile LevelSource client;

    private LiveLevels() {}

    public static void registerServer(LevelSource source) {
        server = source;
    }

    public static void registerClient(LevelSource source) {
        client = source;
    }

    public static void reset() {
        server = null;
        client = null;
    }

    public static LevelSource current(String operation) {
        LevelSource s = server;
        LevelSource c = client;
        if (s != null && s.onOwningThread()) return s;
        if (c != null && c.onOwningThread()) return c;
        boolean anyLevels = (s != null && s.hasLevels()) || (c != null && c.hasLevels());
        if (!anyLevels) return null;
        throw new WDCThreadException(operation);
    }

    public static LevelChunk loadedChunk(String operation, String dimensionId, int chunkX, int chunkZ) {
        LevelSource source = current(operation);
        if (source == null) return null;
        Level level = source.levelOf(dimensionId);
        if (level == null) return null;
        return real(source.chunkNow(level, chunkX, chunkZ));
    }

    public static LevelChunk real(LevelChunk chunk) {
        return chunk == null || chunk instanceof EmptyLevelChunk ? null : chunk;
    }

    public static Executor executorOf(Level level) {
        if (level == null) return null;
        LevelSource source = level.isClientSide() ? client : server;
        return source == null ? null : source::execute;
    }

    public static Executor executorOf(String dimensionId) {
        LevelSource s = server;
        if (s != null && s.hasLevels() && s.levelOf(dimensionId) != null) return s::execute;
        LevelSource c = client;
        if (c != null && c.hasLevels() && c.levelOf(dimensionId) != null) return c::execute;
        return null;
    }

    public static boolean isOwningThread(Level level) {
        if (level == null) return false;
        LevelSource source = level.isClientSide() ? client : server;
        return source != null && source.onOwningThread();
    }

    public static void requireOwningThread(Level level, String operation) {
        if (!isOwningThread(level)) throw new WDCThreadException(operation);
    }

    public static LevelChunk chunkNow(Level level, int chunkX, int chunkZ) {
        if (level == null) return null;
        LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
        return real(chunk);
    }

    public static WDCChunkAttachment attachmentOf(LevelChunk chunk) {
        return chunk instanceof WDCChunkHolder holder ? holder.wdc$attachment() : null;
    }
}

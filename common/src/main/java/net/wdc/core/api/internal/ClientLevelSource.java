package net.wdc.core.api.internal;

import net.wdc.core.world.live.LevelSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;

public final class ClientLevelSource implements LevelSource {

    @Override
    public boolean isClient() {
        return true;
    }

    @Override
    public boolean hasLevels() {
        return Minecraft.getInstance().level != null;
    }

    @Override
    public boolean onOwningThread() {
        return Minecraft.getInstance().isSameThread();
    }

    @Override
    public Level levelOf(String dimensionId) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || dimensionId == null) return null;
        return level.dimension().location().toString().equals(dimensionId) ? level : null;
    }

    @Override
    public void execute(Runnable task) {
        Minecraft.getInstance().execute(task);
    }

    @Override
    public LevelChunk chunkNow(Level level, int chunkX, int chunkZ) {
        return level instanceof ClientLevel client ? client.getChunkSource().getChunk(chunkX, chunkZ, ChunkStatus.FULL, false) : null;
    }
}

package net.wdc.core.world.live;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

public interface LevelSource {

    boolean isClient();

    boolean hasLevels();

    boolean onOwningThread();

    Level levelOf(String dimensionId);

    LevelChunk chunkNow(Level level, int chunkX, int chunkZ);

    void execute(Runnable task);
}

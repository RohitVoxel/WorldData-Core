package net.wdc.core.api.world;

import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.wdc.core.api.request.WDCBiomeInfo;
import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.debug.WDCOps;
import net.wdc.core.debug.monitor.MonitorApi;
import net.wdc.core.debug.monitor.WDCApiMonitor;
import net.wdc.core.world.live.BiomeIds;
import net.wdc.core.config.ScanLimits;
import net.wdc.core.config.WDCConfig;
import net.wdc.core.world.live.LiveLevels;
import net.wdc.core.world.live.Locators;
import net.wdc.core.world.live.WDCThreadException;
import net.wdc.core.world.voxel.BiomePalette;

import java.util.List;
import java.util.concurrent.CompletableFuture;

public final class BiomesApi {

    private static final String OPERATION = "biomes (biome data comes from loaded chunks on the game thread)";

    private static void enter(MonitorApi api, long key, Level level) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.SCAN_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(api, key);
        if (!LiveLevels.isOwningThread(level)) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_OFF_THREAD_REJECTED);
            throw new WDCThreadException(OPERATION);
        }
    }

    private static Holder<Biome> holderAt(Level level, int x, int y, int z) {
        LevelChunk chunk = LiveLevels.chunkNow(level, x >> 4, z >> 4);
        return chunk == null ? null : chunk.getNoiseBiome(x >> 2, y >> 2, z >> 2);
    }

    public String biomeIdAt(Level level, int x, int y, int z) {
        enter(MonitorApi.BIOME_ID_AT, WDCApiMonitor.posKey(x, y, z), level);
        Holder<Biome> holder = holderAt(level, x, y, z);
        return holder == null ? null : BiomeIds.idOrUnknown(holder);
    }

    public WDCBiomeInfo biomeAt(Level level, int x, int y, int z) {
        enter(MonitorApi.BIOME_INFO_AT, WDCApiMonitor.posKey(x, y, z), level);
        Holder<Biome> holder = holderAt(level, x, y, z);
        if (holder == null) return WDCBiomeInfo.NONE;
        return BiomeIds.infoOrUnknown(holder);
    }

    public int readQuarts(Level level, int quartX, int quartY, int quartZ, int sizeX, int sizeY, int sizeZ, int[] outIndices, List<String> outPalette) {
        enter(MonitorApi.READ_QUARTS, WDCApiMonitor.posKey(quartX << 2, quartY << 2, quartZ << 2), level);
        if (outIndices == null || outPalette == null) throw new IllegalArgumentException("outIndices and outPalette must not be null");
        if (sizeX < 1 || sizeY < 1 || sizeZ < 1) throw new IllegalArgumentException("sizes must be at least 1");
        long cells = (long) sizeX * sizeY * sizeZ;
        if (cells > outIndices.length) throw new IllegalArgumentException("outIndices must hold at least " + cells + " entries but has " + outIndices.length);
        BiomePalette palette = new BiomePalette();
        int loaded = 0;
        int n = 0;
        int lastChunkX = Integer.MIN_VALUE;
        int lastChunkZ = Integer.MIN_VALUE;
        LevelChunk lastChunk = null;
        for (int dy = 0; dy < sizeY; dy++) {
            for (int dz = 0; dz < sizeZ; dz++) {
                for (int dx = 0; dx < sizeX; dx++) {
                    int qx = quartX + dx;
                    int qz = quartZ + dz;
                    if ((qx >> 2) != lastChunkX || (qz >> 2) != lastChunkZ) {
                        lastChunkX = qx >> 2;
                        lastChunkZ = qz >> 2;
                        lastChunk = LiveLevels.chunkNow(level, lastChunkX, lastChunkZ);
                    }
                    LevelChunk chunk = lastChunk;
                    if (chunk == null) {
                        outIndices[n++] = -1;
                        continue;
                    }
                    Holder<Biome> holder = chunk.getNoiseBiome(qx, quartY + dy, qz);
                    int index = palette.find(holder);
                    if (index < 0) index = palette.add(holder, BiomeIds.idOrUnknown(holder));
                    outIndices[n++] = index;
                    loaded++;
                }
            }
        }
        outPalette.clear();
        for (int i = 0; i < palette.size(); i++) outPalette.add(palette.id(i));
        return loaded;
    }

    public CompletableFuture<LocateResult> locateAsync(Level level, String biomeIdOrTag, int centerX, int centerY, int centerZ, int radiusBlocks) {
        return locateAsync(level, biomeIdOrTag, centerX, centerY, centerZ, radiusBlocks, 32, 64);
    }

    public CompletableFuture<LocateResult> locateAsync(Level level, String biomeIdOrTag, int centerX, int centerY, int centerZ, int radiusBlocks, int horizontalStep, int verticalStep) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.SCAN_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(MonitorApi.BIOMES_LOCATE_ASYNC, WDCApiMonitor.posKey(centerX, centerY, centerZ));
        if (biomeIdOrTag == null || biomeIdOrTag.isBlank()) throw new IllegalArgumentException("biomeIdOrTag must not be null or blank");
        if (horizontalStep < 1 || verticalStep < 1) throw new IllegalArgumentException("steps must be at least 1");
        int cap = ScanLimits.locateRadiusChunks(WDCConfig.get().maxLocateRadiusChunks) * 16;
        if (radiusBlocks < 0 || radiusBlocks > cap) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
            throw new IllegalArgumentException("radiusBlocks must be within 0.." + cap + " (maxLocateRadiusChunks * 16) but was " + radiusBlocks);
        }
        if (!LiveLevels.isOwningThread(level)) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_OFF_THREAD_REJECTED);
            throw new WDCThreadException(OPERATION);
        }
        return Locators.biome(level, biomeIdOrTag, centerX, centerY, centerZ, radiusBlocks, horizontalStep, verticalStep);
    }
}

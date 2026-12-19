package net.wdc.core.api.structures;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.wdc.core.config.ScanLimits;
import net.wdc.core.config.WDCConfig;
import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.debug.WDCOps;
import net.wdc.core.debug.monitor.MonitorApi;
import net.wdc.core.debug.monitor.WDCApiMonitor;
import net.wdc.core.api.world.LocateResult;
import net.wdc.core.world.live.LiveLevels;
import net.wdc.core.world.live.Locators;
import net.wdc.core.world.live.WDCThreadException;

import java.util.Comparator;
import java.util.concurrent.CompletableFuture;
import java.util.Map;

public final class StructuresApi {

    public static final int MAX_RADIUS = 1024;

    private static final String OPERATION = "structure queries";

    public StructureHits findLoadedInRadius(Level level, int centerX, int centerZ, int radius, StructureHits out) {
        if (!LiveLevels.isOwningThread(level)) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_OFF_THREAD_REJECTED);
            throw new WDCThreadException(OPERATION);
        }
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.SCAN_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(MonitorApi.FIND_LOADED_IN_RADIUS, WDCApiMonitor.posKey(centerX, 0, centerZ));
        if (radius < 0 || radius > MAX_RADIUS) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
            throw new IllegalArgumentException("radius must be within 0.." + MAX_RADIUS + " but was " + radius);
        }
        StructureHits target = out == null ? new StructureHits() : out;
        target.reset();
        Registry<Structure> registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        int limit = ScanLimits.floodVisited(WDCConfig.get().defaultFloodFillMaxVisited);
        long r2 = (long) radius * radius;
        for (int cz = (centerZ - radius) >> 4; cz <= (centerZ + radius) >> 4; cz++) {
            for (int cx = (centerX - radius) >> 4; cx <= (centerX + radius) >> 4; cx++) {
                target.chunksChecked++;
                LevelChunk chunk = LiveLevels.chunkNow(level, cx, cz);
                if (chunk == null) continue;
                target.chunksLoaded++;
                for (Map.Entry<Structure, StructureStart> entry : chunk.getAllStarts().entrySet()) {
                    StructureStart start = entry.getValue();
                    if (start == null || !start.isValid()) continue;
                    BoundingBox box = start.getBoundingBox();
                    long dx = Math.max(0, Math.max(box.minX() - centerX, centerX - box.maxX()));
                    long dz = Math.max(0, Math.max(box.minZ() - centerZ, centerZ - box.maxZ()));
                    if (dx * dx + dz * dz > r2) continue;
                    ResourceLocation id = registry.getKey(entry.getKey());
                    if (target.found.size() >= limit) {
                        target.capped = true;
                        continue;
                    }
                    target.found.add(new WDCStructureInfo(id == null ? "unknown" : id.toString(), cx, cz,
                            box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()));
                }
            }
        }
        target.found.sort(Comparator.comparingInt(WDCStructureInfo::startChunkZ).thenComparingInt(WDCStructureInfo::startChunkX).thenComparing(WDCStructureInfo::structureId));
        return target;
    }

    public CompletableFuture<LocateResult> locateAsync(Level level, String structureIdOrTag, int centerX, int centerZ, int radiusChunks) {
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.SCAN_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(MonitorApi.STRUCTURES_LOCATE_ASYNC, WDCApiMonitor.posKey(centerX, 0, centerZ));
        if (structureIdOrTag == null || structureIdOrTag.isBlank()) throw new IllegalArgumentException("structureIdOrTag must not be null or blank");
        int cap = ScanLimits.locateRadiusChunks(WDCConfig.get().maxLocateRadiusChunks);
        if (radiusChunks < 0 || radiusChunks > cap) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
            throw new IllegalArgumentException("radiusChunks must be within 0.." + cap + " (maxLocateRadiusChunks) but was " + radiusChunks);
        }
        if (!LiveLevels.isOwningThread(level)) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_OFF_THREAD_REJECTED);
            throw new WDCThreadException(OPERATION);
        }
        return Locators.structure(level, structureIdOrTag, centerX, centerZ, radiusChunks);
    }
}

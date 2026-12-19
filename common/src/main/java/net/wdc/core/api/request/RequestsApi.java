package net.wdc.core.api.request;

import net.wdc.core.debug.WDCOps;
import net.wdc.core.debug.monitor.MonitorApi;
import net.wdc.core.debug.monitor.MonitorOutcome;
import net.wdc.core.debug.monitor.WDCApiMonitor;
import net.wdc.core.world.live.LevelSource;
import net.wdc.core.world.live.LiveLevels;
import net.wdc.core.world.live.LiveTopology;
import net.wdc.core.world.live.WDCChunkAttachment;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

public final class RequestsApi {

    private static final String OPERATION = "chunk reads";

    private static final int SLOTS = 32;

    private static final class Pointer {
        final LevelSource source;
        final String dimensionId;
        final int chunkX;
        final int chunkZ;
        final int epoch;
        final WDCChunkAttachment owner;
        final WDCChunkResult result;

        Pointer(LevelSource source, String dimensionId, int chunkX, int chunkZ, int epoch, WDCChunkAttachment owner, WDCChunkResult result) {
            this.source = source;
            this.dimensionId = dimensionId;
            this.chunkX = chunkX;
            this.chunkZ = chunkZ;
            this.epoch = epoch;
            this.owner = owner;
            this.result = result;
        }
    }

    private final GlobalBlockStateRegistry registry;
    private final ThreadLocal<Pointer[]> pointers = ThreadLocal.withInitial(() -> new Pointer[SLOTS]);

    public RequestsApi(GlobalBlockStateRegistry registry) {
        this.registry = registry;
    }

    public WDCChunkResult chunk(String dimensionId, int chunkX, int chunkZ) {
        WDCOps.query();
        if (dimensionId == null) throw new IllegalArgumentException("dimensionId must not be null");
        WDCChunkResult built = read(dimensionId, chunkX, chunkZ);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(MonitorApi.CHUNK, built.monitorOutcome(), WDCApiMonitor.chunkKey(chunkX, chunkZ));
        return built;
    }

    public WDCChunkResult peek(String dimensionId, int chunkX, int chunkZ) {
        WDCOps.query();
        if (dimensionId == null) throw new IllegalArgumentException("dimensionId must not be null");
        WDCChunkResult built = read(dimensionId, chunkX, chunkZ);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(MonitorApi.PEEK, built.monitorOutcome(), WDCApiMonitor.chunkKey(chunkX, chunkZ));
        return built;
    }

    public WDCAvailability availability(String dimensionId, int chunkX, int chunkZ) {
        WDCOps.query();
        WDCChunkResult built = read(dimensionId, chunkX, chunkZ);
        WDCAvailability answer = built.isUsable() ? WDCAvailability.LIVE : WDCAvailability.UNAVAILABLE;
        if (WDCApiMonitor.enabled) {
            WDCApiMonitor.hit(MonitorApi.AVAILABILITY, answer == WDCAvailability.LIVE ? MonitorOutcome.LIVE : MonitorOutcome.UNAVAILABLE,
                    WDCApiMonitor.chunkKey(chunkX, chunkZ));
        }
        return answer;
    }

    private WDCChunkResult read(String dimensionId, int chunkX, int chunkZ) {
        LevelSource source = LiveLevels.current(OPERATION);
        if (source == null) {
            return new WDCChunkResult(chunkX, chunkZ, null, null, registry, WDCSide.SERVER, WDCAcquisitionStatus.NOT_AVAILABLE);
        }
        int epoch = LiveTopology.epoch();
        int slot = (chunkX * 31 ^ chunkZ) & (SLOTS - 1);
        Pointer[] table = pointers.get();
        Pointer hit = table[slot];
        if (hit != null && hit.epoch == epoch && hit.chunkX == chunkX && hit.chunkZ == chunkZ && hit.source == source
                && !hit.owner.unloaded && (hit.dimensionId == dimensionId || hit.dimensionId.equals(dimensionId))) {
            return hit.result;
        }
        WDCSide side = source.isClient() ? WDCSide.CLIENT : WDCSide.SERVER;
        Level level = source.levelOf(dimensionId);
        if (level == null) return new WDCChunkResult(chunkX, chunkZ, null, null, registry, side, WDCAcquisitionStatus.NOT_AVAILABLE);
        LevelChunk chunk = net.wdc.core.world.live.LiveLevels.real(source.chunkNow(level, chunkX, chunkZ));
        if (chunk == null) return new WDCChunkResult(chunkX, chunkZ, null, level, registry, side, null);
        WDCChunkAttachment owner = net.wdc.core.world.live.LiveLevels.attachmentOf(chunk);
        if (owner == null || owner.unloaded) return new WDCChunkResult(chunkX, chunkZ, chunk, level, registry, side, null);
        Object cached = owner.resultView;
        if (cached instanceof WDCChunkResult result && result.matches(level, registry, side)) {
            table[slot] = new Pointer(source, dimensionId, chunkX, chunkZ, epoch, owner, result);
            return result;
        }
        WDCChunkResult built = new WDCChunkResult(chunkX, chunkZ, chunk, level, registry, side, null);
        owner.resultView = built;
        table[slot] = new Pointer(source, dimensionId, chunkX, chunkZ, epoch, owner, built);
        return built;
    }
}

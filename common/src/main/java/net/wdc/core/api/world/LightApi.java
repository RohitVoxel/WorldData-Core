package net.wdc.core.api.world;

import net.minecraft.world.level.Level;
import net.wdc.core.api.internal.LightSource;
import net.wdc.core.api.internal.LiveLight;
import net.wdc.core.api.request.WDCLightInfo;
import net.wdc.core.api.request.WDCLightResult;
import net.wdc.core.debug.WDCOps;
import net.wdc.core.debug.monitor.MonitorApi;
import net.wdc.core.debug.monitor.MonitorOutcome;
import net.wdc.core.debug.monitor.WDCApiMonitor;
import net.wdc.core.world.live.LiveLevels;

import java.util.Optional;

public final class LightApi {

    private static final String OPERATION = "light reads";

    private final LightSource source;

    public LightApi(LightSource source) {
        this.source = source == null ? LightSource.UNAVAILABLE : source;
    }

    public LightSource source() {
        return source;
    }

    public Optional<WDCLightInfo> lightAt(String dimensionId, int blockX, int blockY, int blockZ) {
        requireDimension(dimensionId);
        WDCOps.query();
        Optional<WDCLightInfo> found = source.lightAt(dimensionId, blockX, blockY, blockZ);
        if (WDCApiMonitor.enabled) {
            WDCApiMonitor.hit(MonitorApi.LIGHT_AT, found.isPresent() ? MonitorOutcome.LIVE : MonitorOutcome.UNAVAILABLE,
                    WDCApiMonitor.posKey(blockX, blockY, blockZ));
        }
        return found;
    }

    public WDCLightResult read(String dimensionId, int blockX, int blockY, int blockZ) {
        requireDimension(dimensionId);
        WDCOps.query();
        WDCLightResult result = source.read(dimensionId, blockX, blockY, blockZ);
        if (WDCApiMonitor.enabled) {
            WDCApiMonitor.hit(MonitorApi.LIGHT_READ, lightOutcome(result), WDCApiMonitor.posKey(blockX, blockY, blockZ));
        }
        return result;
    }

    public int lightPackedAt(String dimensionId, int blockX, int blockY, int blockZ) {
        requireDimension(dimensionId);
        WDCOps.query();
        int packed = source.packedAt(dimensionId, blockX, blockY, blockZ);
        if (WDCApiMonitor.enabled) {
            WDCApiMonitor.hit(MonitorApi.LIGHT_PACKED_AT, packed >= 0 ? MonitorOutcome.LIVE : MonitorOutcome.UNAVAILABLE,
                    WDCApiMonitor.posKey(blockX, blockY, blockZ));
        }
        return packed;
    }

    public int skyLightAt(String dimensionId, int blockX, int blockY, int blockZ) {
        requireDimension(dimensionId);
        WDCOps.query();
        int packed = source.packedAt(dimensionId, blockX, blockY, blockZ);
        if (WDCApiMonitor.enabled) {
            WDCApiMonitor.hit(MonitorApi.SKY_LIGHT_AT, packed >= 0 ? MonitorOutcome.LIVE : MonitorOutcome.UNAVAILABLE,
                    WDCApiMonitor.posKey(blockX, blockY, blockZ));
        }
        return packed < 0 ? -1 : packed & 15;
    }

    public int blockLightAt(String dimensionId, int blockX, int blockY, int blockZ) {
        requireDimension(dimensionId);
        WDCOps.query();
        int packed = source.packedAt(dimensionId, blockX, blockY, blockZ);
        if (WDCApiMonitor.enabled) {
            WDCApiMonitor.hit(MonitorApi.BLOCK_LIGHT_AT, packed >= 0 ? MonitorOutcome.LIVE : MonitorOutcome.UNAVAILABLE,
                    WDCApiMonitor.posKey(blockX, blockY, blockZ));
        }
        return packed < 0 ? -1 : (packed >> 4) & 15;
    }

    private static int packedOf(Level level, int blockX, int blockY, int blockZ) {
        requireLevel(level);
        WDCOps.query();
        return LiveLight.packed(level, blockX, blockY, blockZ);
    }

    private static void watch(MonitorApi api, int packed, int blockX, int blockY, int blockZ) {
        if (WDCApiMonitor.enabled) {
            WDCApiMonitor.hit(api, packed >= 0 ? MonitorOutcome.LIVE : MonitorOutcome.UNAVAILABLE, WDCApiMonitor.posKey(blockX, blockY, blockZ));
        }
    }

    public int lightPackedAt(Level level, int blockX, int blockY, int blockZ) {
        int packed = packedOf(level, blockX, blockY, blockZ);
        watch(MonitorApi.LIGHT_PACKED_AT, packed, blockX, blockY, blockZ);
        return packed;
    }

    public int skyLightAt(Level level, int blockX, int blockY, int blockZ) {
        int packed = packedOf(level, blockX, blockY, blockZ);
        watch(MonitorApi.SKY_LIGHT_AT, packed, blockX, blockY, blockZ);
        return packed < 0 ? -1 : packed & 15;
    }

    public int blockLightAt(Level level, int blockX, int blockY, int blockZ) {
        int packed = packedOf(level, blockX, blockY, blockZ);
        watch(MonitorApi.BLOCK_LIGHT_AT, packed, blockX, blockY, blockZ);
        return packed < 0 ? -1 : (packed >> 4) & 15;
    }

    public WDCLightResult read(Level level, int blockX, int blockY, int blockZ) {
        int packed = packedOf(level, blockX, blockY, blockZ);
        watch(MonitorApi.LIGHT_READ, packed, blockX, blockY, blockZ);
        return LiveLight.resultOf(packed);
    }

    public Optional<WDCLightInfo> lightAt(Level level, int blockX, int blockY, int blockZ) {
        int packed = packedOf(level, blockX, blockY, blockZ);
        watch(MonitorApi.LIGHT_AT, packed, blockX, blockY, blockZ);
        return LiveLight.resultOf(packed).toOptional();
    }

    public int batchPacked(Level level, int[] positions, int count, int[] outPacked) {
        requireLevel(level);
        if (positions == null || outPacked == null) throw new IllegalArgumentException("positions and outPacked must not be null");
        if (count < 0 || positions.length < (long) count * 3L || outPacked.length < count) {
            throw new IllegalArgumentException("positions must hold 3 * count ints and outPacked must hold count ints");
        }
        WDCOps.query();
        int loaded = LiveLight.batch(level, positions, count, outPacked);
        if (WDCApiMonitor.enabled) {
            WDCApiMonitor.hit(MonitorApi.LIGHT_BATCH_PACKED, loaded > 0 ? MonitorOutcome.LIVE : MonitorOutcome.UNAVAILABLE,
                    count > 0 ? WDCApiMonitor.posKey(positions[0], positions[1], positions[2]) : 0L);
        }
        return loaded;
    }

    public int readBox(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int[] outPacked) {
        requireLevel(level);
        if (minX > maxX || minY > maxY || minZ > maxZ) throw new IllegalArgumentException("min must not exceed max");
        if (outPacked == null) throw new IllegalArgumentException("outPacked must not be null");
        long volume = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        if (volume > outPacked.length) {
            throw new IllegalArgumentException("outPacked must hold at least " + volume + " entries but has " + outPacked.length);
        }
        WDCOps.query();
        int loaded = LiveLight.box(level, minX, minY, minZ, maxX, maxY, maxZ, outPacked);
        if (WDCApiMonitor.enabled) {
            WDCApiMonitor.hit(MonitorApi.LIGHT_READ_BOX, loaded > 0 ? MonitorOutcome.LIVE : MonitorOutcome.UNAVAILABLE,
                    WDCApiMonitor.posKey(minX, minY, minZ));
        }
        return loaded;
    }

    private static void requireLevel(Level level) {
        if (level == null) throw new IllegalArgumentException("level must not be null");
        LiveLevels.requireOwningThread(level, OPERATION);
    }

    private static MonitorOutcome lightOutcome(WDCLightResult result) {
        if (result == null) return MonitorOutcome.UNAVAILABLE;
        return switch (result.status()) {
            case PRESENT -> MonitorOutcome.LIVE;
            case UNLOADED -> MonitorOutcome.UNLOADED;
            case PENDING -> MonitorOutcome.PENDING;
            default -> MonitorOutcome.UNAVAILABLE;
        };
    }

    private static void requireDimension(String dimensionId) {
        if (dimensionId == null || dimensionId.isEmpty()) throw new IllegalArgumentException("dimensionId must not be null or empty");
    }
}

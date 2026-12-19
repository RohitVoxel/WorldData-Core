package net.wdc.core.api.internal;

import net.wdc.core.api.request.WDCLightInfo;
import net.wdc.core.api.request.WDCLightResult;
import net.wdc.core.debug.WDCMetrics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;

import java.util.Optional;

public final class ClientLightSource implements LightSource {

    private final LiveLight.LevelView view = new LiveLight.LevelView();

    @Override
    public Optional<WDCLightInfo> lightAt(String dimensionId, int blockX, int blockY, int blockZ) {
        return read(dimensionId, blockX, blockY, blockZ).toOptional();
    }

    @Override
    public int packedAt(String dimensionId, int blockX, int blockY, int blockZ) {
        Minecraft client = Minecraft.getInstance();
        if (!client.isSameThread()) {
            WDCMetrics.increment(WDCMetrics.Counter.LIGHT_READ_OFF_THREAD);
            return LiveLight.UNAVAILABLE_PACKED;
        }
        ClientLevel level = client.level;
        if (level == null || !DimensionIds.nameOf(level.dimension()).equals(dimensionId)) return LiveLight.UNAVAILABLE_PACKED;
        try {
            return LiveLight.packed(view.bind(level), blockX, blockY, blockZ);
        } finally {
            view.release();
        }
    }

    @Override
    public WDCLightResult read(String dimensionId, int blockX, int blockY, int blockZ) {
        Minecraft client = Minecraft.getInstance();
        if (!client.isSameThread()) {
            WDCMetrics.increment(WDCMetrics.Counter.LIGHT_READ_OFF_THREAD);
            return WDCLightResult.UNAVAILABLE;
        }
        ClientLevel level = client.level;
        if (level == null || !DimensionIds.nameOf(level.dimension()).equals(dimensionId)) return WDCLightResult.NO_WORLD;
        try {
            return LiveLight.read(view.bind(level), blockX, blockY, blockZ);
        } finally {
            view.release();
        }
    }
}

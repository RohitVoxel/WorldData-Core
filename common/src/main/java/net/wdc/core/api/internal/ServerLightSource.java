package net.wdc.core.api.internal;

import net.wdc.core.api.request.WDCLightInfo;
import net.wdc.core.api.request.WDCLightResult;
import net.wdc.core.debug.WDCMetrics;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.Optional;
import java.util.function.Supplier;

public final class ServerLightSource implements LightSource {

    private final Supplier<MinecraftServer> serverSupplier;
    private final LiveLight.LevelView view = new LiveLight.LevelView();
    private MinecraftServer lastServer;
    private String lastDimensionId;
    private ServerLevel lastLevel;

    public ServerLightSource(Supplier<MinecraftServer> serverSupplier) {
        if (serverSupplier == null) throw new IllegalArgumentException("serverSupplier must not be null");
        this.serverSupplier = serverSupplier;
    }

    @Override
    public Optional<WDCLightInfo> lightAt(String dimensionId, int blockX, int blockY, int blockZ) {
        return read(dimensionId, blockX, blockY, blockZ).toOptional();
    }

    @Override
    public int packedAt(String dimensionId, int blockX, int blockY, int blockZ) {
        MinecraftServer server = serverSupplier.get();
        if (server == null) return LiveLight.UNAVAILABLE_PACKED;
        if (Thread.currentThread() != server.getRunningThread()) {
            WDCMetrics.increment(WDCMetrics.Counter.LIGHT_READ_OFF_THREAD);
            return LiveLight.UNAVAILABLE_PACKED;
        }
        ServerLevel level = liveLevel(server, dimensionId);
        if (level == null) return LiveLight.UNAVAILABLE_PACKED;
        return LiveLight.packed(view.bind(level), blockX, blockY, blockZ);
    }

    @Override
    public WDCLightResult read(String dimensionId, int blockX, int blockY, int blockZ) {
        MinecraftServer server = serverSupplier.get();
        if (server == null) return WDCLightResult.NO_WORLD;
        if (Thread.currentThread() != server.getRunningThread()) {
            WDCMetrics.increment(WDCMetrics.Counter.LIGHT_READ_OFF_THREAD);
            return WDCLightResult.UNAVAILABLE;
        }
        ServerLevel level = liveLevel(server, dimensionId);
        if (level == null) return WDCLightResult.NO_WORLD;
        return LiveLight.read(view.bind(level), blockX, blockY, blockZ);
    }

    private static ServerLevel levelOf(MinecraftServer server, String dimensionId) {
        ResourceKey<Level> dimension;
        try {
            dimension = DimensionIds.keyOf(dimensionId);
        } catch (RuntimeException invalid) {
            return null;
        }
        return server.getLevel(dimension);
    }

    private ServerLevel liveLevel(MinecraftServer server, String dimensionId) {
        ServerLevel cached = lastLevel;
        if (cached != null && server == lastServer && dimensionId.equals(lastDimensionId)) return cached;
        ServerLevel level = levelOf(server, dimensionId);
        if (level == null) return null;
        lastServer = server;
        lastDimensionId = dimensionId;
        lastLevel = level;
        return level;
    }
}

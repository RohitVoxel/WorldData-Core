package net.wdc.core.core;

import net.wdc.core.api.WDC;
import net.wdc.core.api.internal.ServerLevelSource;
import net.wdc.core.api.internal.ServerLightSource;
import net.wdc.core.api.internal.ServerWorldStateSource;
import net.wdc.core.api.internal.WorldAuthority;
import net.wdc.core.config.WDCConfig;
import net.wdc.core.debug.session.WDCSession;
import net.wdc.core.world.live.LiveHooks;
import net.wdc.core.world.live.LiveLevels;
import net.wdc.core.world.live.LiveSummary;
import net.wdc.core.world.live.LiveVersions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ServerObserver {

    private static final Logger LOGGER = LoggerFactory.getLogger("WorldData/Server");

    private static volatile MinecraftServer runningServer;
    private static boolean installed;

    private ServerObserver() {}

    public static synchronized void install() {
        if (installed) return;
        WDCConfig.load();
        WDC.registerServerWorldStateSource(new ServerWorldStateSource(() -> runningServer));
        WDC.registerServerLightSource(new ServerLightSource(() -> runningServer));
        LiveLevels.registerServer(new ServerLevelSource(() -> runningServer));
        installed = true;
        LOGGER.info("WorldData Core live server reads initialized.");
    }

    public static void onServerStarting(MinecraftServer server) {
        install();
        WorldAuthority.serverStarted(Thread.currentThread());
    }

    public static void onServerStarted(MinecraftServer server) {
        runningServer = server;
        WorldAuthority.serverStarted(Thread.currentThread());
    }

    public static void onTickPre(MinecraftServer server) {
        WDCSession.onTickStart();
    }

    public static void onTickPost(MinecraftServer server) {
        runningServer = server;
        WDCSession.onTickEnd();
    }

    public static void onChunkLoad(ServerLevel level, LevelChunk chunk) {
        LiveSummary.buildEager(LiveLevels.attachmentOf(chunk));
    }

    public static void onChunkUnload(ServerLevel level, LevelChunk chunk) {
        LiveHooks.unbindChunk(chunk, chunk.getSections());
    }

    public static void onServerStopping(MinecraftServer server) {
        WDCSession.onServerStopping();
        if (!installed) return;
        LiveVersions.bumpLevelUnloadEpoch();
        runningServer = null;
        WorldAuthority.serverStopped();
    }

    public static boolean isInstalled() {
        return installed;
    }
}

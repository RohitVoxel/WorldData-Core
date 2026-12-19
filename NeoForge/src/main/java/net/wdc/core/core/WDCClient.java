package net.wdc.core.core;

import com.mojang.blaze3d.platform.InputConstants;
import net.wdc.core.api.client.ClientApi;
import net.wdc.core.api.client.ClientApiImpl;
import net.wdc.core.api.internal.ClientApiRegistry;
import net.wdc.core.api.internal.ClientLevelSource;
import net.wdc.core.api.internal.ClientLightSource;
import net.wdc.core.api.internal.ClientWorldStateSource;
import net.wdc.core.camera.CameraManager;
import net.wdc.core.compat.CompatibilityManager;
import net.wdc.core.config.WDCConfig;
import net.wdc.core.debug.OpsPanel;
import net.wdc.core.world.live.LiveHooks;
import net.wdc.core.world.live.LiveLevels;
import net.wdc.core.world.live.LiveVersions;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

@Mod(value = WDCCommon.MOD_ID, dist = Dist.CLIENT)
public final class WDCClient {

    private static final CompatibilityManager COMPATIBILITY_MANAGER = new CompatibilityManager();
    private static final ClientApi CLIENT_API = new ClientApiImpl();

    private static final KeyMapping OPS_EXTERNAL_KEY = new KeyMapping("key.worlddata_core.toggle_ops_external",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F7, "key.categories.worlddata_core");
    private static final KeyMapping OPS_INTERNAL_KEY = new KeyMapping("key.worlddata_core.toggle_ops_internal",
            InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8, "key.categories.worlddata_core");

    private static ResourceKey<Level> currentDimension = null;
    private static boolean initialized = false;

    public WDCClient(IEventBus modBus) {
        init();

        modBus.addListener(WDCClient::onRegisterKeys);

        NeoForgeCommands.register();

        NeoForge.EVENT_BUS.addListener(WDCClient::onRenderLevelStage);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, WDCClient::onClientTickPost);
        NeoForge.EVENT_BUS.addListener(WDCClient::onChunkUnload);
        NeoForge.EVENT_BUS.addListener(WDCClient::onLoggingOut);
    }

    private static void onRegisterKeys(RegisterKeyMappingsEvent event) {
        event.register(OPS_EXTERNAL_KEY);
        event.register(OPS_INTERNAL_KEY);
    }

    private static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.cameraEntity == null) return;
        onRenderStart(event.getCamera(), event.getProjectionMatrix(), event.getFrustum(),
                event.getPartialTick().getGameTimeDeltaPartialTick(true));
    }

    private static void onClientTickPost(ClientTickEvent.Post event) {
        while (OPS_EXTERNAL_KEY.consumeClick()) OpsPanel.toggleExternal();
        while (OPS_INTERNAL_KEY.consumeClick()) OpsPanel.toggleInternal();
    }

    private static void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ClientLevel) || !(event.getChunk() instanceof LevelChunk chunk)) return;
        LiveHooks.unbindChunk(chunk, chunk.getSections());
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        CameraManager.reset();
        COMPATIBILITY_MANAGER.reset();
        currentDimension = null;
        LiveVersions.bumpLevelUnloadEpoch();
    }

    private static void init() {
        if (initialized) return;
        initialized = true;

        WDCConfig.load();
        OpsPanel.loadFrom(WDCConfig.get());
        COMPATIBILITY_MANAGER.initialize();
        LiveLevels.registerClient(new ClientLevelSource());
        ClientApiRegistry.register(() -> CLIENT_API, new ClientWorldStateSource(), new ClientLightSource());
    }

    private static void onRenderStart(Camera camera, Matrix4f projectionMatrix, Frustum frustum, float tickDelta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        CameraManager.publish(camera, projectionMatrix, frustum, tickDelta);

        ResourceKey<Level> newDimension = mc.level.dimension();
        if (currentDimension != null && !currentDimension.equals(newDimension)) LiveVersions.bumpLevelUnloadEpoch();
        currentDimension = newDimension;
    }

    @SuppressWarnings("unused")
    public static CompatibilityManager getCompatibilityManager() { return COMPATIBILITY_MANAGER; }
}

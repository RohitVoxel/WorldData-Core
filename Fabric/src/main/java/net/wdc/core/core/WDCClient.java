package net.wdc.core.core;

import com.mojang.blaze3d.platform.InputConstants;
import net.wdc.core.api.WDCTickPhase;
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
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.client.Camera;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;

public final class WDCClient implements ClientModInitializer {

    private static final CompatibilityManager COMPATIBILITY_MANAGER = new CompatibilityManager();
    private static final ClientApi CLIENT_API = new ClientApiImpl();

    private static ResourceKey<Level> currentDimension = null;
    private static boolean initialized = false;

    @Override
    public void onInitializeClient() {
        init();

        KeyMapping opsExternalKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.worlddata_core.toggle_ops_external",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F7, "key.categories.worlddata_core"));
        KeyMapping opsInternalKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.worlddata_core.toggle_ops_internal",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F8, "key.categories.worlddata_core"));
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (opsExternalKey.consumeClick()) OpsPanel.toggleExternal();
            while (opsInternalKey.consumeClick()) OpsPanel.toggleInternal();
        });

        WorldRenderEvents.START.register(context -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.cameraEntity == null) return;
            onRenderStart(context.camera(), context.projectionMatrix(), context.frustum(),
                    context.tickCounter().getGameTimeDeltaPartialTick(true));
        });

        FabricCommands.register();

        ClientTickEvents.START_CLIENT_TICK.addPhaseOrdering(WDCTickPhase.BEGIN, Event.DEFAULT_PHASE);
        ClientTickEvents.END_CLIENT_TICK.addPhaseOrdering(Event.DEFAULT_PHASE, WDCTickPhase.DRAIN);

        ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> LiveHooks.unbindChunk(chunk, chunk.getSections()));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> onDisconnect());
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

    private static void onDisconnect() {
        CameraManager.reset();
        COMPATIBILITY_MANAGER.reset();
        currentDimension = null;
        LiveVersions.bumpLevelUnloadEpoch();
    }

    @SuppressWarnings("unused")
    public static CompatibilityManager getCompatibilityManager() { return COMPATIBILITY_MANAGER; }
}

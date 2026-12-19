package net.wdc.core.debug.mixin;

import net.wdc.core.world.live.LiveVersions;
import net.minecraft.client.multiplayer.ClientChunkCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientChunkCache.class)
public abstract class ClientChunkCacheMixin {

    @Inject(method = "updateViewCenter", at = @At("RETURN"))
    private void wdc$viewCenterChanged(int chunkX, int chunkZ, CallbackInfo ci) {
        LiveVersions.bumpLevelUnloadEpoch();
    }

    @Inject(method = "updateViewRadius", at = @At("RETURN"))
    private void wdc$viewRadiusChanged(int radius, CallbackInfo ci) {
        LiveVersions.bumpLevelUnloadEpoch();
    }
}

package net.wdc.core.mixin;

import net.wdc.core.world.live.LiveHooks;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChunkAccess.class)
public abstract class ChunkAccessBiomeMixin {

    @Inject(method = "fillBiomesFromNoise", at = @At("RETURN"))
    private void wdc$afterFillBiomes(BiomeResolver resolver, Climate.Sampler sampler, CallbackInfo ci) {
        LiveHooks.afterBiomesChanged(this);
    }
}

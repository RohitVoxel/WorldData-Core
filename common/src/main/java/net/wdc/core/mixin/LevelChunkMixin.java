package net.wdc.core.mixin;

import net.wdc.core.world.live.LiveHooks;
import net.wdc.core.world.live.WDCChunkAttachment;
import net.wdc.core.world.live.WDCChunkHolder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.EmptyLevelChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.blending.BlendingData;
import net.minecraft.world.ticks.LevelChunkTicks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelChunk.class)
public abstract class LevelChunkMixin implements WDCChunkHolder {

    @Unique
    private volatile WDCChunkAttachment wdc$attachment;

    @Override
    public WDCChunkAttachment wdc$attachment() {
        return wdc$attachment;
    }

    @Override
    public void wdc$attach(WDCChunkAttachment attachment) {
        this.wdc$attachment = attachment;
    }

    @Inject(method = "<init>(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/chunk/UpgradeData;"
            + "Lnet/minecraft/world/ticks/LevelChunkTicks;Lnet/minecraft/world/ticks/LevelChunkTicks;J"
            + "[Lnet/minecraft/world/level/chunk/LevelChunkSection;Lnet/minecraft/world/level/chunk/LevelChunk$PostLoadProcessor;"
            + "Lnet/minecraft/world/level/levelgen/blending/BlendingData;)V", at = @At("RETURN"))
    private void wdc$bind(Level level, ChunkPos pos, UpgradeData data, LevelChunkTicks<?> blockTicks, LevelChunkTicks<?> fluidTicks,
                          long inhabitedTime, LevelChunkSection[] sections, LevelChunk.PostLoadProcessor postLoad,
                          BlendingData blendingData, CallbackInfo ci) {
        if ((Object) this instanceof EmptyLevelChunk) return;
        LevelChunk self = (LevelChunk) (Object) this;
        LiveHooks.bindChunk(self, self.getSections(), pos.x, pos.z, self.getMinSection(), level::getGameTime, !level.isClientSide);
    }

    @Inject(method = "replaceWithPacketData", at = @At("RETURN"))
    private void wdc$afterPacketData(FriendlyByteBuf buffer, CompoundTag heightmaps, java.util.function.Consumer<?> output, CallbackInfo ci) {
        LiveHooks.afterChunkDataReplaced(this);
    }

    @Inject(method = "replaceBiomes", at = @At("RETURN"))
    private void wdc$afterReplaceBiomes(FriendlyByteBuf buffer, CallbackInfo ci) {
        LiveHooks.afterBiomesChanged(this);
    }
}

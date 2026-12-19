package net.wdc.core.mixin;

import net.wdc.core.world.live.LiveHooks;
import net.wdc.core.world.live.WDCSectionAttachment;
import net.wdc.core.world.live.WDCSectionHolder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunkSection.class)
public abstract class LevelChunkSectionMixin implements WDCSectionHolder {

    @Shadow
    private short nonEmptyBlockCount;

    @Unique
    private volatile WDCSectionAttachment wdc$attachment;

    @Override
    public WDCSectionAttachment wdc$attachment() {
        return wdc$attachment;
    }

    @Override
    public void wdc$attach(WDCSectionAttachment attachment) {
        this.wdc$attachment = attachment;
    }

    @Override
    public int wdc$nonEmptyBlockCount() {
        return nonEmptyBlockCount;
    }

    @Inject(method = "setBlockState(IIILnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;",
            at = @At("RETURN"))
    private void wdc$afterSetBlockState(int x, int y, int z, BlockState state, boolean useLocks, CallbackInfoReturnable<BlockState> cir) {
        WDCSectionAttachment attachment = this.wdc$attachment;
        if (attachment == null || attachment.owner == null) return;
        LiveHooks.afterSetBlockState((LevelChunkSection) (Object) this, x, y, z, cir.getReturnValue(), state);
    }

    @Inject(method = "read(Lnet/minecraft/network/FriendlyByteBuf;)V", at = @At("RETURN"))
    private void wdc$afterRead(FriendlyByteBuf buffer, CallbackInfo ci) {
        LiveHooks.afterSectionRead((LevelChunkSection) (Object) this);
    }
}

package net.wdc.core.mixin;

import net.minecraft.util.SimpleBitStorage;
import net.wdc.core.world.section.IntegrityPolicy;
import net.wdc.core.world.section.StorageProbe;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SimpleBitStorage.class)
public abstract class SimpleBitStorageMixin implements StorageProbe {

    @Shadow
    @Final
    private long[] data;

    @Unique
    private int wdc$writes;

    @Unique
    private int wdc$rawAccesses;

    @Override
    public int wdc$writes() {
        return wdc$writes;
    }

    @Override
    public int wdc$rawAccesses() {
        return wdc$rawAccesses;
    }

    @Override
    public long[] wdc$words() {
        return data;
    }

    @Inject(method = "getAndSet(II)I", at = @At("HEAD"))
    private void wdc$countGetAndSet(int index, int value, CallbackInfoReturnable<Integer> cir) {
        wdc$writes++;
    }

    @Inject(method = "set(II)V", at = @At("HEAD"))
    private void wdc$countSet(int index, int value, CallbackInfo ci) {
        wdc$writes++;
    }

    @Inject(method = "getRaw()[J", at = @At("HEAD"))
    private void wdc$countGetRaw(CallbackInfoReturnable<long[]> cir) {
        if (IntegrityPolicy.autoDetectGetRawAccess()) wdc$rawAccesses++;
    }
}

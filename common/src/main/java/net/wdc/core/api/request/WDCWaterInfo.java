package net.wdc.core.api.request;

public record WDCWaterInfo(
        boolean isWater,
        boolean isLava,
        boolean isFluid,
        boolean isSource,
        boolean isFlowing,
        int fluidLevel,
        boolean isFalling
) {

    public static final WDCWaterInfo NONE = new WDCWaterInfo(false, false, false, false, false, -1, false);

    public static WDCWaterInfo of(net.wdc.core.world.storage.GlobalBlockStateRegistry registry, int stateId) {
        return WDCBlockInfos.waterOf(registry, stateId);
    }
}

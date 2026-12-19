package net.wdc.core.world.live;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.wdc.core.api.request.WDCBiomeInfo;

public final class BiomeIds {

    public static final String UNKNOWN_ID = "unknown";

    private BiomeIds() {}

    public static String idOf(Holder<Biome> holder) {
        if (holder instanceof Holder.Reference<Biome> reference) return reference.key().location().toString();
        return holder.unwrapKey().map(key -> key.location().toString()).orElse(null);
    }

    public static String idOrUnknown(Holder<Biome> holder) {
        String id = idOf(holder);
        return id == null ? UNKNOWN_ID : id;
    }

    public static WDCBiomeInfo infoOf(Holder<Biome> holder) {
        String id = idOf(holder);
        if (id == null) return WDCBiomeInfo.NONE;
        Biome biome = holder.value();
        return new WDCBiomeInfo(id, biome.getBaseTemperature(), biome.hasPrecipitation());
    }

    public static WDCBiomeInfo infoOrUnknown(Holder<Biome> holder) {
        String id = idOrUnknown(holder);
        Biome biome = holder.value();
        return new WDCBiomeInfo(id, biome.getBaseTemperature(), biome.hasPrecipitation());
    }
}

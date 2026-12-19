package net.wdc.core.world.ingestion;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.properties.Property;
import net.wdc.core.world.storage.BlockStateKey;

import java.util.concurrent.ConcurrentHashMap;

public final class PropertyDomains {

    private static final int NOT_A_CROP = -1;
    private static final ConcurrentHashMap<String, Integer> MATURE_AGE = new ConcurrentHashMap<>();

    private PropertyDomains() {}

    public static boolean isMatureCrop(BlockStateKey key) {
        String age = key.properties().get("age");
        if (age == null) return false;
        int value;
        try {
            value = Integer.parseInt(age);
        } catch (NumberFormatException e) {
            return false;
        }
        Integer cached = MATURE_AGE.get(key.blockId());
        if (cached == null) {
            int found = describe(key.blockId());
            if (found == NOT_A_CROP) return false;
            MATURE_AGE.put(key.blockId(), found);
            cached = found;
        }
        return value == cached;
    }

    private static int describe(String blockId) {
        if (!GameBootstrap.isReady()) return NOT_A_CROP;
        ResourceLocation id = ResourceLocation.tryParse(blockId);
        if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) return NOT_A_CROP;
        Block block = BuiltInRegistries.BLOCK.get(id);
        boolean crop = block instanceof CropBlock || block instanceof StemBlock || block instanceof NetherWartBlock
                || block instanceof CocoaBlock || block instanceof SweetBerryBushBlock || block instanceof PitcherCropBlock;
        if (!crop) return NOT_A_CROP;
        return maxOf(block, "age");
    }

    private static int maxOf(Block block, String propertyName) {
        Property<?> property = block.getStateDefinition().getProperty(propertyName);
        if (property == null) return NOT_A_CROP;
        int max = NOT_A_CROP;
        for (Comparable<?> value : property.getPossibleValues()) {
            try {
                max = Math.max(max, Integer.parseInt(nameOf(property, value)));
            } catch (NumberFormatException e) {
                return NOT_A_CROP;
            }
        }
        return max;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String nameOf(Property property, Comparable value) {
        return property.getName(value);
    }
}

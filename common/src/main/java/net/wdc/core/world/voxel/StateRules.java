package net.wdc.core.world.voxel;

import net.wdc.core.api.acoustics.MaterialWeights;
import net.wdc.core.world.material.WDCFluidInfo;
import net.wdc.core.world.material.WDCMaterial;
import net.wdc.core.world.storage.BlockToken;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;
import net.wdc.core.world.storage.StateTags;

import java.util.Set;

public final class StateRules {

    private static final Set<String> SOFT_BLOCKS = Set.of("minecraft:moss_block", "minecraft:moss_carpet", "minecraft:snow_block",
            "minecraft:snow", "minecraft:powder_snow");

    public static final int FLUID_NONE = 0;
    public static final int FLUID_WATER = 1;
    public static final int FLUID_LAVA = 2;
    public static final int FLUID_OTHER = 3;

    private StateRules() {}

    private static boolean valid(GlobalBlockStateRegistry registry, int id) {
        return id >= 0 && id < registry.size();
    }

    public static StateTest solid(GlobalBlockStateRegistry registry) {
        return id -> {
            if (!valid(registry, id)) return false;
            int tags = registry.tagMaskOf(id);
            return (tags & StateTags.BLOCKS_MOTION) != 0 && (tags & StateTags.FLUID) == 0;
        };
    }

    public static StateTest solidExceptLeaves(GlobalBlockStateRegistry registry) {
        return id -> {
            if (!valid(registry, id)) return false;
            int tags = registry.tagMaskOf(id);
            return (tags & StateTags.BLOCKS_MOTION) != 0 && (tags & (StateTags.FLUID | StateTags.LEAVES)) == 0;
        };
    }

    public static StateTest passable(GlobalBlockStateRegistry registry) {
        StateTest solid = solid(registry);
        return id -> valid(registry, id) && !solid.test(id);
    }

    public static StateTest airLike(GlobalBlockStateRegistry registry) {
        return id -> valid(registry, id) && BlockToken.isAir(registry.tokenOf(id));
    }

    public static StateTest fluid(GlobalBlockStateRegistry registry) {
        return id -> valid(registry, id) && registry.fluidInfoOf(id).present();
    }

    public static StateTest barrier(GlobalBlockStateRegistry registry) {
        StateTest solid = solid(registry);
        StateTest fluid = fluid(registry);
        return id -> solid.test(id) || fluid.test(id);
    }

    public static StateTest groundCover(GlobalBlockStateRegistry registry) {
        return id -> {
            if (!valid(registry, id)) return false;
            int tags = registry.tagMaskOf(id);
            if ((tags & (StateTags.PLANT | StateTags.CROP)) != 0) return true;
            if ((tags & (StateTags.BLOCKS_MOTION | StateTags.FLUID)) != 0) return false;
            if (BlockToken.isAir(registry.tokenOf(id))) return false;
            return !registry.fluidInfoOf(id).present();
        };
    }

    public static StateTest tagged(GlobalBlockStateRegistry registry, int tagBits) {
        return id -> valid(registry, id) && (registry.tagMaskOf(id) & tagBits) != 0;
    }

    public static StateTest material(GlobalBlockStateRegistry registry, WDCMaterial material) {
        return id -> valid(registry, id) && registry.materialTagOf(id).material() == material;
    }

    public static StateTest blocks(GlobalBlockStateRegistry registry, String... blockIds) {
        Set<String> set = Set.of(blockIds);
        return id -> valid(registry, id) && set.contains(registry.keyOf(id).blockId());
    }

    public static StateTest lightEmitting(GlobalBlockStateRegistry registry) {
        return id -> valid(registry, id) && BlockToken.has(registry.tokenOf(id), BlockToken.FLAG_EMISSIVE);
    }

    public static int fluidKind(GlobalBlockStateRegistry registry, int id) {
        if (!valid(registry, id)) return FLUID_NONE;
        WDCFluidInfo info = registry.fluidInfoOf(id);
        if (!info.present()) return FLUID_NONE;
        return switch (info.kind()) {
            case WATER -> FLUID_WATER;
            case LAVA -> FLUID_LAVA;
            default -> FLUID_OTHER;
        };
    }

    public static int acousticClass(GlobalBlockStateRegistry registry, int id) {
        if (!valid(registry, id)) return MaterialWeights.STONE;
        WDCMaterial material = registry.materialTagOf(id).material();
        int tags = registry.tagMaskOf(id);
        if (material == WDCMaterial.WATER || material == WDCMaterial.LAVA || (tags & StateTags.FLUID) != 0) return MaterialWeights.WATER;
        if (material == WDCMaterial.GLASS || (tags & StateTags.GLASS) != 0) return MaterialWeights.GLASS;
        if (material == WDCMaterial.WOOD || (tags & (StateTags.LOG | StateTags.PLANKS)) != 0) return MaterialWeights.WOOD;
        if (material == WDCMaterial.WOOL || material == WDCMaterial.LEAVES || material == WDCMaterial.PLANT
                || material == WDCMaterial.CROP || material == WDCMaterial.SNOW
                || (tags & (StateTags.WOOL | StateTags.LEAVES | StateTags.PLANT | StateTags.CROP | StateTags.SNOW)) != 0) {
            return MaterialWeights.SOFT;
        }
        String blockId = registry.keyOf(id).blockId();
        if (SOFT_BLOCKS.contains(blockId) || blockId.endsWith("_carpet")) return MaterialWeights.SOFT;
        return MaterialWeights.STONE;
    }
}

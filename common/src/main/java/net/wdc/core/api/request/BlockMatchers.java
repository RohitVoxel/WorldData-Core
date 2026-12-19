package net.wdc.core.api.request;

import net.wdc.core.world.storage.BlockToken;
import net.wdc.core.world.storage.StateTags;

import java.util.Set;

public final class BlockMatchers {

    private static final Set<String> HEAT_BLOCKS = Set.of("minecraft:fire", "minecraft:soul_fire", "minecraft:magma_block",
            "minecraft:campfire", "minecraft:soul_campfire", "minecraft:lava_cauldron");
    private static final Set<String> SOUND_BLOCKS = Set.of("minecraft:moss_block", "minecraft:moss_carpet", "minecraft:snow_block",
            "minecraft:snow", "minecraft:powder_snow");

    public static final BlockMatcher AIR = BlockMatcher.air();
    public static final BlockMatcher SOLID = BlockMatcher.solid();
    public static final BlockMatcher FULL_CUBE = BlockMatcher.preset("full_cube", true,
            (r, id) -> (r.tagMaskOf(id) & StateTags.BLOCKS_MOTION) != 0 && BlockToken.has(r.tokenOf(id), BlockToken.FLAG_OPAQUE));
    public static final BlockMatcher FLUID = BlockMatcher.fluid();
    public static final BlockMatcher WATER = BlockMatcher.ofMaterial(WDCMaterial.WATER);
    public static final BlockMatcher LAVA = BlockMatcher.ofMaterial(WDCMaterial.LAVA);
    public static final BlockMatcher FOLIAGE = BlockMatcher.ofStateTag(WDCStateTag.LEAVES);
    public static final BlockMatcher LOGS = BlockMatcher.ofStateTag(WDCStateTag.LOG);
    public static final BlockMatcher SHORT_PLANTS = BlockMatcher.preset("short_plants", true,
            (r, id) -> (r.tagMaskOf(id) & (StateTags.PLANT | StateTags.CROP)) != 0);
    public static final BlockMatcher ORES = BlockMatcher.ofStateTag(WDCStateTag.ORE);
    public static final BlockMatcher HEAT_SOURCES = BlockMatcher.preset("heat_sources", true,
            (r, id) -> r.materialTagOf(id).material() == net.wdc.core.world.material.WDCMaterial.LAVA || HEAT_BLOCKS.contains(r.keyOf(id).blockId()));
    public static final BlockMatcher LIGHT_EMITTING = BlockMatcher.preset("light_emitting", true,
            (r, id) -> BlockToken.has(r.tokenOf(id), BlockToken.FLAG_EMISSIVE));
    public static final BlockMatcher SOUND_ABSORBING = BlockMatcher.preset("sound_absorbing", true,
            (r, id) -> (r.tagMaskOf(id) & StateTags.WOOL) != 0 || SOUND_BLOCKS.contains(r.keyOf(id).blockId())
                    || r.keyOf(id).blockId().endsWith("_carpet"));

    public static final BlockMatcher WATERLOGGED = BlockMatcher.ofProperty("waterlogged", "true");
    public static final BlockMatcher POWERED = BlockMatcher.ofProperty("powered", "true");
    public static final BlockMatcher MATURE_CROPS = BlockMatcher.preset("mature_crops", true,
            (r, id) -> net.wdc.core.world.ingestion.PropertyDomains.isMatureCrop(r.keyOf(id)));

    private BlockMatchers() {}
}

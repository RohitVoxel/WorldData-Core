package net.wdc.core.world.live;

import net.minecraft.world.level.Level;
import net.wdc.core.api.request.BlockMatcher;
import net.wdc.core.api.snapshot.WDCRegionSnapshot;
import net.wdc.core.api.environment.SurroundingsSummary;
import net.wdc.core.api.acoustics.MaterialOverrides;
import net.wdc.core.api.acoustics.MaterialWeights;
import net.wdc.core.config.ScanLimits;
import net.wdc.core.config.WDCConfig;
import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.world.ingestion.ImmovableTable;
import net.wdc.core.world.material.WDCMaterial;
import net.wdc.core.world.ingestion.MinecraftTagTest;
import net.wdc.core.world.storage.ClassTables;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;
import net.wdc.core.world.storage.StateTags;
import net.wdc.core.world.voxel.SnapshotVoxels;
import net.wdc.core.world.voxel.StateRules;
import net.wdc.core.world.voxel.OverrideTable;
import net.wdc.core.world.voxel.StateTest;
import net.wdc.core.world.voxel.VoxelSource;

import java.util.function.IntUnaryOperator;

public final class ScanSupport {

    private static volatile Rules cached;

    private ScanSupport() {}

    public static final class Rules {
        public final GlobalBlockStateRegistry registry;
        public final StateTest solid;
        public final StateTest roofSolid;
        public final StateTest passable;
        public final StateTest airLike;
        public final StateTest fluid;
        public final StateTest barrier;
        public final StateTest groundCover;
        public final StateTest[] surroundings;
        public final IntUnaryOperator acousticClass;
        public final IntUnaryOperator fluidKind;
        public final StateTest lava;
        public final StateTest hazard;
        public final StateTest standFloor;
        public final StateTest standBody;
        public final IntUnaryOperator immovableMask;
        public final ClassTables classes;

        Rules(GlobalBlockStateRegistry registry) {
            this.registry = registry;
            this.solid = StateRules.solid(registry);
            this.roofSolid = StateRules.solidExceptLeaves(registry);
            this.passable = StateRules.passable(registry);
            this.airLike = StateRules.airLike(registry);
            this.fluid = StateRules.fluid(registry);
            this.barrier = StateRules.barrier(registry);
            this.groundCover = StateRules.groundCover(registry);
            this.acousticClass = id -> StateRules.acousticClass(registry, id);
            this.fluidKind = id -> StateRules.fluidKind(registry, id);
            this.lava = StateRules.material(registry, WDCMaterial.LAVA);
            StateTest dangerous = StateRules.blocks(registry, "minecraft:fire", "minecraft:soul_fire", "minecraft:magma_block", "minecraft:campfire",
                    "minecraft:soul_campfire", "minecraft:lava_cauldron", "minecraft:cactus", "minecraft:sweet_berry_bush", "minecraft:wither_rose",
                    "minecraft:powder_snow", "minecraft:cobweb", "minecraft:pointed_dripstone");
            StateTest lavaTest = this.lava;
            this.hazard = id -> lavaTest.test(id) || dangerous.test(id);
            StateTest solidTest = this.solid;
            StateTest fluidTest = this.fluid;
            StateTest hazardTest = this.hazard;
            this.standFloor = id -> solidTest.test(id) && !hazardTest.test(id);
            this.standBody = id -> id >= 0 && !solidTest.test(id) && !fluidTest.test(id) && !hazardTest.test(id);
            this.immovableMask = new ImmovableTable(registry);
            this.classes = registry.classTables();
            StateTest[] categories = new StateTest[SurroundingsSummary.CATEGORIES];
            categories[SurroundingsSummary.AIR] = airLike;
            categories[SurroundingsSummary.SOLID] = solid;
            categories[SurroundingsSummary.FOLIAGE] = StateRules.tagged(registry, StateTags.LEAVES);
            categories[SurroundingsSummary.WATER] = StateRules.material(registry, WDCMaterial.WATER);
            categories[SurroundingsSummary.LAVA] = StateRules.material(registry, WDCMaterial.LAVA);
            categories[SurroundingsSummary.FIRE] = StateRules.blocks(registry, "minecraft:fire", "minecraft:soul_fire");
            categories[SurroundingsSummary.SNOW] = StateRules.material(registry, WDCMaterial.SNOW);
            categories[SurroundingsSummary.STONE] = StateRules.material(registry, WDCMaterial.STONE);
            categories[SurroundingsSummary.LOGS] = StateRules.tagged(registry, StateTags.LOG);
            categories[SurroundingsSummary.LIGHT_EMITTING] = StateRules.lightEmitting(registry);
            this.surroundings = categories;
        }
    }

    public static Rules rules() {
        GlobalBlockStateRegistry registry = LiveStates.get().registry();
        Rules local = cached;
        if (local != null && local.registry == registry) return local;
        local = new Rules(registry);
        cached = local;
        return local;
    }

    public static void reset() {
        cached = null;
    }

    public static VoxelSource live(Level level, String operation) {
        if (!LiveLevels.isOwningThread(level)) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_OFF_THREAD_REJECTED);
            throw new WDCThreadException(operation);
        }
        return new LiveVoxels(level);
    }

    public static VoxelSource snapshot(WDCRegionSnapshot region) {
        if (region == null) throw new IllegalArgumentException("region must not be null");
        return new SnapshotVoxels(region, LiveStates.get().registry());
    }

    public static StateTest test(BlockMatcher matcher) {
        if (matcher == null) throw new IllegalArgumentException("matcher must not be null");
        BlockMatcher.View view = matcher.view();
        return new StateTest() {
            @Override
            public boolean test(int stateId) {
                return stateId >= 0 && view.test(stateId);
            }

            @Override
            public Object handle() {
                return matcher;
            }
        };
    }

    public static StateTest orNot(StateTest base, BlockMatcher extra, boolean exclude) {
        if (extra == null) return base;
        StateTest other = test(extra);
        if (exclude) return id -> base.test(id) && !other.test(id);
        return id -> base.test(id) || other.test(id);
    }

    public static OverrideTable overrides(MaterialOverrides overrides) {
        if (overrides == null || overrides.isEmpty()) return null;
        return overrides.table(rules().registry, MinecraftTagTest.INSTANCE);
    }

    public static MaterialWeights weightsOrDefault(MaterialWeights weights) {
        return weights == null ? MaterialWeights.DEFAULT : weights;
    }

    public static int radiusCap() {
        return ScanLimits.scanRadius(WDCConfig.get().maxScanRadius);
    }

    public static int checkRadius(int radius, String what) {
        int cap = radiusCap();
        if (radius < 0) throw new IllegalArgumentException(what + " must not be negative but was " + radius);
        if (radius > cap) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
            throw new IllegalArgumentException(what + " " + radius + " exceeds the configured maximum " + cap + " (maxScanRadius)");
        }
        return cap;
    }

    public static void checkBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        if (maxX < minX || maxY < minY || maxZ < minZ) throw new IllegalArgumentException("the box is empty: min must not exceed max");
        int extent = ScanLimits.maxBoxExtent(radiusCap());
        long sx = (long) maxX - minX + 1;
        long sy = (long) maxY - minY + 1;
        long sz = (long) maxZ - minZ + 1;
        if (sx > extent || sy > extent || sz > extent) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
            throw new IllegalArgumentException("the box is " + sx + "x" + sy + "x" + sz + " but each side may be at most " + extent + " blocks (maxScanRadius)");
        }
    }
}

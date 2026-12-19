package net.wdc.core.world.ingestion;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.PowderSnowBlock;
import net.minecraft.world.level.block.ScaffoldingBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.wdc.core.api.navigation.PathClass;
import net.wdc.core.world.storage.BlockStateKey;
import net.wdc.core.world.storage.ClassTables;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;

public final class MinecraftClassRows {

    private static final BlockPos FAR_POS = new BlockPos(1234567, 91, -7654321);

    private MinecraftClassRows() {}

    public static void install(GlobalBlockStateRegistry registry) {
        if (registry == null) return;
        registry.setClassComputer(id -> compute(registry, id));
        try {
            installMalus();
        } catch (RuntimeException | LinkageError unavailable) {
            PathClass.resetMalus();
        }
    }

    public static void installMalus() {
        float[] table = new float[PathClass.COUNT];
        for (PathType type : PathType.values()) {
            int cls = PathClass.fromName(type.name());
            if (cls != PathClass.CUSTOM) table[cls] = type.getMalus();
        }
        PathClass.installMalus(table);
    }

    public static ClassTables.Row compute(GlobalBlockStateRegistry registry, int id) {
        BlockStateKey key = registry.keyOf(id);
        BlockState state = MinecraftStateMeta.stateOf(key);
        if (state == null) return null;
        return new ClassTables.Row(shapeOf(state, key), pathOf(state), blastOf(state), supportOf(state));
    }

    static int shapeOf(BlockState state, BlockStateKey key) {
        try {
            Block block = state.getBlock();
            boolean dynamic = state.hasOffsetFunction() || block instanceof ScaffoldingBlock || block instanceof PowderSnowBlock
                    || block instanceof MovingPistonBlock || block instanceof ShulkerBoxBlock;
            if (!dynamic && state.hasBlockEntity() && !key.blockId().startsWith("minecraft:")) dynamic = true;
            VoxelShape shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO, CollisionContext.empty());
            if (!dynamic) {
                VoxelShape far = state.getCollisionShape(EmptyBlockGetter.INSTANCE, FAR_POS, CollisionContext.empty());
                if (!sameBounds(shape, far)) dynamic = true;
            }
            if (dynamic) return ClassTables.SHAPE_DYNAMIC | ClassTables.SHAPE_LARGE;
            if (shape.isEmpty()) return ClassTables.SHAPE_EMPTY;
            if (Block.isShapeFullBlock(shape)) return ClassTables.SHAPE_FULL_CUBE;
            return ClassTables.SHAPE_PARTIAL | (state.hasLargeCollisionShape() ? ClassTables.SHAPE_LARGE : 0);
        } catch (RuntimeException | LinkageError unsupported) {
            return ClassTables.SHAPE_DYNAMIC | ClassTables.SHAPE_LARGE;
        }
    }

    private static boolean sameBounds(VoxelShape a, VoxelShape b) {
        if (a.isEmpty() || b.isEmpty()) return a.isEmpty() == b.isEmpty();
        AABB x = a.bounds();
        AABB y = b.bounds();
        return x.equals(y);
    }

    static int pathOf(BlockState state) {
        try {
            PathType type = PathProbe.read(new SingleState(state), BlockPos.ZERO);
            return type == null ? PathClass.BLOCKED : PathClass.fromName(type.name());
        } catch (RuntimeException | LinkageError unsupported) {
            return PathClass.BLOCKED;
        }
    }

    static float blastOf(BlockState state) {
        try {
            FluidState fluid = state.getFluidState();
            if (state.isAir() && fluid.isEmpty()) return ClassTables.NO_RESISTANCE;
            return Math.max(state.getBlock().getExplosionResistance(), fluid.getExplosionResistance());
        } catch (RuntimeException | LinkageError unsupported) {
            return 0.0F;
        }
    }

    static int supportOf(BlockState state) {
        try {
            Block block = state.getBlock();
            if (block instanceof SlimeBlock) return ClassTables.SUPPORT_SLIME;
            if (block instanceof HoneyBlock) return ClassTables.SUPPORT_HONEY;
            if (block instanceof MagmaBlock) return ClassTables.SUPPORT_MAGMA;
            if (block.getFriction() > 0.9F) return ClassTables.SUPPORT_ICE;
            if (block.getSpeedFactor() < 1.0F && !(block instanceof BaseRailBlock)) return ClassTables.SUPPORT_SOUL_SAND;
            return ClassTables.SUPPORT_NORMAL;
        } catch (RuntimeException | LinkageError unsupported) {
            return ClassTables.SUPPORT_NORMAL;
        }
    }

    private static final class PathProbe extends WalkNodeEvaluator {

        static PathType read(BlockGetter getter, BlockPos pos) {
            return getPathTypeFromState(getter, pos);
        }
    }

    private record SingleState(BlockState state) implements BlockGetter {

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return state;
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return state.getFluidState();
        }

        @Override
        public int getHeight() {
            return 384;
        }

        @Override
        public int getMinBuildHeight() {
            return -64;
        }
    }
}

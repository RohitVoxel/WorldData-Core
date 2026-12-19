package net.wdc.core.world.ingestion;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.PushReaction;
import net.wdc.core.api.spatial.ImmovableReport;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;

import java.util.Arrays;
import java.util.function.IntUnaryOperator;

public final class ImmovableTable implements IntUnaryOperator {

    private static final byte COMPUTED = (byte) 0x80;

    private final GlobalBlockStateRegistry registry;
    private volatile byte[] cache = new byte[256];

    public ImmovableTable(GlobalBlockStateRegistry registry) {
        this.registry = registry;
    }

    @Override
    public int applyAsInt(int stateId) {
        if (stateId < 0 || stateId >= registry.size()) return 0;
        byte[] local = cache;
        if (stateId >= local.length) {
            local = Arrays.copyOf(local, Math.max(stateId + 1, local.length * 2));
            cache = local;
        }
        byte value = local[stateId];
        if (value != 0) return value & 0x7F;
        int mask = compute(stateId);
        local[stateId] = (byte) (mask | COMPUTED);
        return mask;
    }

    private int compute(int stateId) {
        BlockState state = MinecraftStateMeta.stateOf(registry.keyOf(stateId));
        if (state == null) return 0;
        int mask = 0;
        try {
            boolean blockEntity = state.hasBlockEntity();
            boolean unbreakable = state.getDestroySpeed(EmptyBlockGetter.INSTANCE, BlockPos.ZERO) < 0.0F;
            if (unbreakable) mask |= ImmovableReport.UNBREAKABLE;
            if (blockEntity) mask |= ImmovableReport.BLOCK_ENTITY;
            if (unbreakable || pistonBlocked(state, blockEntity)) mask |= ImmovableReport.PISTON_BLOCKED;
        } catch (RuntimeException e) {
            return 0;
        }
        return mask;
    }

    private static boolean pistonBlocked(BlockState state, boolean blockEntity) {
        if (state.is(Blocks.OBSIDIAN) || state.is(Blocks.CRYING_OBSIDIAN) || state.is(Blocks.RESPAWN_ANCHOR) || state.is(Blocks.REINFORCED_DEEPSLATE)) return true;
        PushReaction reaction = state.getPistonPushReaction();
        if (reaction == PushReaction.BLOCK) return true;
        if (reaction == PushReaction.DESTROY) return false;
        return blockEntity;
    }
}

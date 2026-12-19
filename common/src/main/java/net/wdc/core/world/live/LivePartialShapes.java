package net.wdc.core.world.live;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.wdc.core.api.physics.ColliderBuffer;
import net.wdc.core.world.voxel.Physics;

public final class LivePartialShapes implements Physics.PartialShapes {

    private final Level level;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private ColliderBuffer target;
    private int baseX;
    private int baseY;
    private int baseZ;
    private int stateId;
    private final Shapes.DoubleLineConsumer consumer = (x1, y1, z1, x2, y2, z2) ->
            target.offer(baseX + x1, baseY + y1, baseZ + z1, baseX + x2, baseY + y2, baseZ + z2, stateId);

    public LivePartialShapes(Level level) {
        if (level == null) throw new IllegalArgumentException("level must not be null");
        this.level = level;
    }

    @Override
    public boolean live() {
        return true;
    }

    @Override
    public void emit(int x, int y, int z, int id, ColliderBuffer out) {
        cursor.set(x, y, z);
        BlockState state = level.getBlockState(cursor);
        VoxelShape shape = state.getCollisionShape(level, cursor, CollisionContext.empty());
        if (shape.isEmpty()) return;
        target = out;
        baseX = x;
        baseY = y;
        baseZ = z;
        stateId = id;
        shape.forAllBoxes(consumer);
    }
}

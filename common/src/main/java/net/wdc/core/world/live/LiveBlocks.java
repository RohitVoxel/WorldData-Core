package net.wdc.core.world.live;

import net.wdc.core.api.request.BlockMatcher;
import net.wdc.core.api.request.WDCProbe;
import net.wdc.core.world.material.WDCFluidInfo;
import net.wdc.core.world.storage.BlockToken;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

public final class LiveBlocks {

    public static final int NORTH = 1;
    public static final int SOUTH = 2;
    public static final int EAST = 4;
    public static final int WEST = 8;
    public static final int UP = 16;
    public static final int DOWN = 32;

    private static final int[] DX = {0, 0, 1, -1, 0, 0};
    private static final int[] DY = {0, 0, 0, 0, 1, -1};
    private static final int[] DZ = {-1, 1, 0, 0, 0, 0};

    private static final ThreadLocal<BlockPos.MutableBlockPos> CURSOR = ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);

    private LiveBlocks() {}

    private static final ThreadLocal<Memo> MEMOS = ThreadLocal.withInitial(Memo::new);

    private static final class Memo {
        Level level;
        long key = Long.MIN_VALUE;
        LevelChunk chunk;
        LevelChunkSection[] sections;
        int minSection;
        boolean noEntities;

        static Memo bind(Level level) {
            Memo memo = MEMOS.get();
            memo.level = level;
            memo.key = Long.MIN_VALUE;
            memo.chunk = null;
            memo.sections = null;
            memo.noEntities = false;
            return memo;
        }

        void release() {
            level = null;
            chunk = null;
            sections = null;
            key = Long.MIN_VALUE;
        }

        LevelChunk chunkAt(int blockX, int blockZ) {
            int cx = blockX >> 4;
            int cz = blockZ >> 4;
            long packed = ((long) cx << 32) ^ (cz & 0xFFFFFFFFL);
            if (packed != key) {
                key = packed;
                chunk = LiveLevels.chunkNow(level, cx, cz);
                if (chunk == null) {
                    sections = null;
                } else {
                    sections = chunk.getSections();
                    minSection = chunk.getMinSection();
                    noEntities = chunk.getBlockEntities().isEmpty();
                }
            }
            return chunk;
        }

        LevelChunkSection sectionAt(int y) {
            LevelChunkSection[] local = sections;
            if (local == null) return null;
            int slot = (y >> 4) - minSection;
            return slot < 0 || slot >= local.length ? null : local[slot];
        }
    }

    private static LevelChunkSection sectionAt(LevelChunk chunk, int y) {
        int slot = (y >> 4) - chunk.getMinSection();
        LevelChunkSection[] sections = chunk.getSections();
        return slot < 0 || slot >= sections.length ? null : sections[slot];
    }

    private static int idAt(Memo memo, int x, int y, int z, int absent) {
        if (memo.chunkAt(x, z) == null) return absent;
        LevelChunkSection section = memo.sectionAt(y);
        if (section == null) return absent;
        return LiveScan.idAtIndex(section, ((y & 15) << 8) | ((z & 15) << 4) | (x & 15));
    }

    public static int stateIdAt(Level level, int x, int y, int z) {
        LiveLevels.requireOwningThread(level, "block reads");
        Memo memo = Memo.bind(level);
        try {
            return idAt(memo, x, y, z, LiveStates.get().registry().defaultAirId());
        } finally {
            memo.release();
        }
    }

    public static int batchStateIds(Level level, int[] xs, int[] ys, int[] zs, int[] outIds) {
        if (xs == null || ys == null || zs == null || outIds == null) throw new IllegalArgumentException("arrays must not be null");
        if (xs.length != ys.length || xs.length != zs.length) {
            throw new IllegalArgumentException("xs, ys and zs must have the same length but were " + xs.length + ", " + ys.length + ", " + zs.length);
        }
        if (outIds.length < xs.length) {
            throw new IllegalArgumentException("outIds must hold at least " + xs.length + " entries but has " + outIds.length);
        }
        LiveLevels.requireOwningThread(level, "block reads");
        int air = LiveStates.get().registry().defaultAirId();
        Memo memo = Memo.bind(level);
        try {
            int resolved = 0;
            for (int i = 0; i < xs.length; i++) {
                int id = idAt(memo, xs[i], ys[i], zs[i], Integer.MIN_VALUE);
                if (id == Integer.MIN_VALUE) {
                    outIds[i] = air;
                } else {
                    outIds[i] = id;
                    resolved++;
                }
            }
            return resolved;
        } finally {
            memo.release();
        }
    }

    public static int neighborMaskAt(Level level, int x, int y, int z, BlockMatcher matcher) {
        if (matcher == null) throw new IllegalArgumentException("matcher must not be null");
        LiveLevels.requireOwningThread(level, "block reads");
        Memo memo = Memo.bind(level);
        try {
            BlockMatcher.View view = matcher.view();
            int mask = 0;
            for (int i = 0; i < 6; i++) {
                int id = idAt(memo, x + DX[i], y + DY[i], z + DZ[i], -1);
                if (id >= 0 && view.test(id)) mask |= 1 << i;
            }
            return mask;
        } finally {
            memo.release();
        }
    }

    public static boolean probeBlockAt(Level level, int x, int y, int z, WDCProbe out) {
        if (out == null) throw new IllegalArgumentException("out must not be null");
        LiveLevels.requireOwningThread(level, "block probes");
        out.reset();
        LevelChunk chunk = LiveLevels.chunkNow(level, x >> 4, z >> 4);
        if (chunk == null) return false;
        LevelChunkSection section = sectionAt(chunk, y);
        if (section == null) return false;
        LiveStates states = LiveStates.get();
        GlobalBlockStateRegistry registry = states.registry();
        BlockState state = section.getBlockState(x & 15, y & 15, z & 15);
        int id = states.idOf(state);
        int token = registry.tokenOf(id);
        out.loaded = true;
        out.stateId = id;
        out.blockId = registry.keyOf(id).blockId();
        WDCFluidInfo fluid = registry.fluidInfoOf(id);
        out.fluidAmount = fluid.amount();
        out.fluidSource = fluid.source();
        out.fluidFalling = fluid.falling();
        out.opaque = BlockToken.has(token, BlockToken.FLAG_OPAQUE);
        out.emissive = BlockToken.has(token, BlockToken.FLAG_EMISSIVE);
        out.motionBlocking = BlockToken.has(token, BlockToken.FLAG_MOTION_BLOCKING);
        out.hasBlockEntity = BlockToken.has(token, BlockToken.FLAG_BLOCK_ENTITY);
        out.redstoneSource = state.isSignalSource();
        BlockPos.MutableBlockPos cursor = CURSOR.get().set(x, y, z);
        out.skyLight = level.getBrightness(LightLayer.SKY, cursor);
        out.blockLight = level.getBrightness(LightLayer.BLOCK, cursor);
        String biomeId = BiomeIds.idOf(level.getBiome(cursor));
        out.biomeId = biomeId == null ? "" : biomeId;
        return true;
    }

    private static BlockEntity blockEntityAt(Memo memo, BlockPos.MutableBlockPos cursor, int x, int y, int z) {
        if (memo.chunkAt(x, z) == null || memo.noEntities) return null;
        LevelChunkSection section = memo.sectionAt(y);
        if (section == null) return null;
        int token = LiveScan.tokenAtIndex(section, ((y & 15) << 8) | ((z & 15) << 4) | (x & 15));
        if (!BlockToken.has(token, BlockToken.FLAG_BLOCK_ENTITY)) return null;
        return memo.chunk.getBlockEntity(cursor.set(x, y, z), LevelChunk.EntityCreationType.CHECK);
    }

    public static int adjacentBlockEntities(Level level, int x, int y, int z, BlockEntity[] out6) {
        if (out6 == null || out6.length < 6) throw new IllegalArgumentException("out6 must hold at least 6 entries");
        LiveLevels.requireOwningThread(level, "block entity reads");
        Memo memo = Memo.bind(level);
        try {
            BlockPos.MutableBlockPos cursor = CURSOR.get();
            int found = 0;
            for (int i = 0; i < 6; i++) {
                BlockEntity entity = blockEntityAt(memo, cursor, x + DX[i], y + DY[i], z + DZ[i]);
                out6[i] = entity;
                if (entity != null) found++;
            }
            return found;
        } finally {
            memo.release();
        }
    }

    public static int collectNeighborBlockEntities(Level level, long[] packedPositions, int count, BlockEntity[] outEndpoints) {
        if (packedPositions == null || outEndpoints == null) throw new IllegalArgumentException("arrays must not be null");
        if (count < 0 || count > packedPositions.length) throw new IllegalArgumentException("count must be within 0.." + packedPositions.length);
        LiveLevels.requireOwningThread(level, "block entity reads");
        Memo memo = Memo.bind(level);
        try {
            return collectEndpoints(memo, packedPositions, count, outEndpoints);
        } finally {
            memo.release();
        }
    }

    private static int collectEndpoints(Memo memo, long[] packedPositions, int count, BlockEntity[] outEndpoints) {
        BlockPos.MutableBlockPos cursor = CURSOR.get();
        int written = 0;
        for (int p = 0; p < count; p++) {
            long packed = packedPositions[p];
            int x = BlockPos.getX(packed);
            int y = BlockPos.getY(packed);
            int z = BlockPos.getZ(packed);
            for (int i = 0; i < 6; i++) {
                int nx = x + DX[i];
                int ny = y + DY[i];
                int nz = z + DZ[i];
                if (contains(packedPositions, count, BlockPos.asLong(nx, ny, nz))) continue;
                BlockEntity entity = blockEntityAt(memo, cursor, nx, ny, nz);
                if (entity == null || contains(outEndpoints, written, entity)) continue;
                if (written >= outEndpoints.length) return written;
                outEndpoints[written++] = entity;
            }
        }
        return written;
    }

    private static boolean contains(long[] values, int count, long needle) {
        for (int i = 0; i < count; i++) if (values[i] == needle) return true;
        return false;
    }

    private static boolean contains(BlockEntity[] values, int count, BlockEntity needle) {
        for (int i = 0; i < count; i++) if (values[i] == needle) return true;
        return false;
    }
}

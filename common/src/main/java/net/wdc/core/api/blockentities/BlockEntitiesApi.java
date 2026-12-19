package net.wdc.core.api.blockentities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.wdc.core.api.request.BlockMatcher;
import net.wdc.core.api.spatial.WDCCoverage;
import net.wdc.core.api.spatial.WDCVisitResult;
import net.wdc.core.config.ScanLimits;
import net.wdc.core.config.WDCConfig;
import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.debug.WDCOps;
import net.wdc.core.debug.monitor.MonitorApi;
import net.wdc.core.debug.monitor.WDCApiMonitor;
import net.wdc.core.world.live.LiveLevels;
import net.wdc.core.world.live.LiveStates;
import net.wdc.core.world.live.ScanSupport;
import net.wdc.core.world.live.WDCThreadException;
import net.wdc.core.world.voxel.PosPack;
import net.wdc.core.world.voxel.StateTest;

import java.util.Arrays;
import java.util.Map;

public final class BlockEntitiesApi {

    private static final String OPERATION = "block entity queries";

    private static void enter(Level level, MonitorApi api, long key) {
        if (!LiveLevels.isOwningThread(level)) {
            WDCMetrics.increment(WDCMetrics.Counter.SCAN_OFF_THREAD_REJECTED);
            throw new WDCThreadException(OPERATION);
        }
        WDCOps.query();
        WDCMetrics.increment(WDCMetrics.Counter.SCAN_CALLS);
        if (WDCApiMonitor.enabled) WDCApiMonitor.hit(api, key);
    }

    private static String typeOf(BlockEntity entity) {
        ResourceLocation id = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(entity.getType());
        return id == null ? "unknown" : id.toString();
    }

    public WDCVisitResult findInBox(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockMatcher blocks, BlockEntityVisitor visitor) {
        enter(level, MonitorApi.BLOCK_ENTITIES_FIND_IN_BOX, WDCApiMonitor.posKey(minX, minY, minZ));
        ScanSupport.checkBox(minX, minY, minZ, maxX, maxY, maxZ);
        StateTest test = blocks == null ? null : ScanSupport.test(blocks);
        LiveStates states = LiveStates.get();
        long[] packed = new long[16];
        int count = 0;
        int chunks = 0;
        int live = 0;
        for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
            for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
                chunks++;
                LevelChunk chunk = LiveLevels.chunkNow(level, cx, cz);
                if (chunk == null) continue;
                live++;
                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    BlockPos pos = entry.getKey();
                    if (pos.getX() < minX || pos.getX() > maxX || pos.getY() < minY || pos.getY() > maxY || pos.getZ() < minZ || pos.getZ() > maxZ) continue;
                    if (test != null && !test.test(states.idOf(entry.getValue().getBlockState()))) continue;
                    if (count == packed.length) packed = Arrays.copyOf(packed, count * 2);
                    packed[count++] = PosPack.pack(pos.getX(), pos.getY(), pos.getZ());
                }
            }
        }
        long[] ordered = Arrays.copyOf(packed, count);
        Arrays.sort(ordered);
        int limit = ScanLimits.floodVisited(WDCConfig.get().defaultFloodFillMaxVisited);
        int visited = 0;
        boolean stopped = false;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (long key : ordered) {
            if (visited >= limit) {
                WDCMetrics.increment(WDCMetrics.Counter.SCAN_CAP_HITS);
                break;
            }
            int x = PosPack.x(key);
            int y = PosPack.y(key);
            int z = PosPack.z(key);
            cursor.set(x, y, z);
            BlockEntity entity = level.getBlockEntity(cursor);
            if (entity == null) continue;
            visited++;
            if (visitor != null && !visitor.visit(x, y, z, states.idOf(entity.getBlockState()), typeOf(entity))) {
                stopped = true;
                break;
            }
        }
        return new WDCVisitResult(visited, stopped, new WDCCoverage(chunks, live, chunks - live));
    }

    public int countInChunk(Level level, int chunkX, int chunkZ) {
        enter(level, MonitorApi.BLOCK_ENTITIES_COUNT_IN_CHUNK, WDCApiMonitor.chunkKey(chunkX, chunkZ));
        LevelChunk chunk = LiveLevels.chunkNow(level, chunkX, chunkZ);
        return chunk == null ? -1 : chunk.getBlockEntities().size();
    }

    public int countByTypeInBox(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, String typeId) {
        enter(level, MonitorApi.BLOCK_ENTITIES_COUNT_BY_TYPE_IN_BOX, WDCApiMonitor.posKey(minX, minY, minZ));
        ScanSupport.checkBox(minX, minY, minZ, maxX, maxY, maxZ);
        if (typeId == null || typeId.isEmpty()) throw new IllegalArgumentException("typeId must not be null or empty");
        ResourceLocation typeKey = ResourceLocation.tryParse(typeId);
        BlockEntityType<?> wanted = typeKey == null ? null : BuiltInRegistries.BLOCK_ENTITY_TYPE.getOptional(typeKey).orElse(null);
        if (wanted == null) return 0;
        int total = 0;
        for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
            for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
                LevelChunk chunk = LiveLevels.chunkNow(level, cx, cz);
                if (chunk == null) continue;
                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    BlockPos pos = entry.getKey();
                    if (pos.getX() < minX || pos.getX() > maxX || pos.getY() < minY || pos.getY() > maxY || pos.getZ() < minZ || pos.getZ() > maxZ) continue;
                    if (entry.getValue().getType() == wanted) total++;
                }
            }
        }
        return total;
    }
}

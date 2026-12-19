package net.wdc.core.api.request;

import net.wdc.core.debug.WDCOps;
import net.wdc.core.debug.monitor.MonitorApi;
import net.wdc.core.debug.monitor.MonitorOutcome;
import net.wdc.core.debug.monitor.WDCApiMonitor;
import net.wdc.core.world.live.BiomeIds;
import net.wdc.core.world.live.LiveHeights;
import net.wdc.core.world.live.LiveLevels;
import net.wdc.core.world.live.LiveScan;
import net.wdc.core.world.live.LiveSummary;
import net.wdc.core.world.live.LiveVersions;
import net.wdc.core.world.live.WDCChunkAttachment;
import net.wdc.core.world.section.ChunkSummary;
import net.wdc.core.world.storage.BlockToken;
import net.wdc.core.world.storage.ColumnHeights;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.List;

public final class WDCChunkResult {

    private final int chunkX;
    private final int chunkZ;
    private final LevelChunk chunk;
    private final Level level;
    private final GlobalBlockStateRegistry registry;
    private final WDCSide side;
    private final WDCAcquisitionStatus acquisitionStatus;
    private final WDCChunkAttachment attachment;
    private WDCChunkView rawView;
    private WDCColumn cachedColumn;
    private WDCHeightmap cachedHeightmap;

    WDCChunkResult(int chunkX, int chunkZ, LevelChunk chunk, Level level, GlobalBlockStateRegistry registry, WDCSide side,
                   WDCAcquisitionStatus status) {
        this.chunkX = chunkX;
        this.chunkZ = chunkZ;
        this.chunk = chunk;
        this.level = level;
        this.registry = registry;
        this.side = side == null ? WDCSide.SERVER : side;
        this.acquisitionStatus = status != null ? status
                : chunk != null ? WDCAcquisitionStatus.DELIVERED : WDCAcquisitionStatus.DATA_UNLOADED;
        this.attachment = chunk == null ? null : LiveLevels.attachmentOf(chunk);
    }

    boolean matches(Level level, GlobalBlockStateRegistry registry, WDCSide side) {
        return this.level == level && this.registry == registry && this.side == (side == null ? WDCSide.SERVER : side);
    }

    public int chunkX() { return chunkX; }
    public int chunkZ() { return chunkZ; }
    public WDCSide side() { return side; }
    public WDCFreshness freshness() { return chunk != null ? WDCFreshness.LIVE : WDCFreshness.UNAVAILABLE; }
    public long version() { return chunk == null ? -1L : LiveVersions.chunkVersion(chunk); }
    public boolean isUsable() { return chunk != null; }
    public WDCAcquisitionStatus acquisitionStatus() { return acquisitionStatus; }
    public boolean isUnloaded() { return acquisitionStatus == WDCAcquisitionStatus.DATA_UNLOADED; }
    public boolean hasFailed() { return acquisitionStatus != WDCAcquisitionStatus.DELIVERED; }
    public long ageMillis() { return chunk == null ? -1L : 0L; }

    public WDCChunkView raw() {
        if (WDCApiMonitor.enabled) watchChunk(MonitorApi.RAW);
        if (chunk == null) return null;
        WDCChunkView view = rawView;
        if (view == null) {
            view = new WDCChunkView(chunk);
            rawView = view;
        }
        return view;
    }

    MonitorOutcome monitorOutcome() {
        if (chunk != null) return MonitorOutcome.LIVE;
        return acquisitionStatus == WDCAcquisitionStatus.DATA_UNLOADED ? MonitorOutcome.UNLOADED : MonitorOutcome.UNAVAILABLE;
    }

    private void watchAt(MonitorApi api, int blockX, int blockY, int blockZ) {
        WDCApiMonitor.hit(api, monitorOutcome(), WDCApiMonitor.posKey(blockX, blockY, blockZ));
    }

    private void watchChunk(MonitorApi api) {
        WDCApiMonitor.hit(api, monitorOutcome(), WDCApiMonitor.chunkKey(chunkX, chunkZ));
    }

    private void watchScan(MonitorApi api, long what) {
        WDCApiMonitor.hit(api, monitorOutcome(), WDCApiMonitor.mixKey(WDCApiMonitor.chunkKey(chunkX, chunkZ), what));
    }

    private boolean contains(int blockX, int blockZ) {
        return (blockX >> 4) == chunkX && (blockZ >> 4) == chunkZ;
    }

    private LevelChunkSection sectionFor(int blockX, int blockY, int blockZ) {
        if (chunk == null || !contains(blockX, blockZ)) return null;
        WDCChunkAttachment owner = attachment;
        LevelChunkSection[] sections = owner == null ? null : owner.sections;
        int minSection = owner == null ? 0 : owner.minSectionY;
        if (sections == null) {
            sections = chunk.getSections();
            minSection = chunk.getMinSection();
        }
        int slot = (blockY >> 4) - minSection;
        return slot < 0 || slot >= sections.length ? null : sections[slot];
    }

    private int rawStateIdAt(int blockX, int blockY, int blockZ) {
        LevelChunkSection section = sectionFor(blockX, blockY, blockZ);
        if (section == null) return GlobalBlockStateRegistry.NULL_ID;
        return LiveScan.idAtIndex(section, ((blockY & 15) << 8) | ((blockZ & 15) << 4) | (blockX & 15));
    }

    public int stateIdAt(int blockX, int blockY, int blockZ) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchAt(MonitorApi.STATE_ID_AT, blockX, blockY, blockZ);
        return rawStateIdAt(blockX, blockY, blockZ);
    }

    public boolean isPresent(int blockX, int blockY, int blockZ) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchAt(MonitorApi.IS_PRESENT, blockX, blockY, blockZ);
        return sectionFor(blockX, blockY, blockZ) != null;
    }

    public boolean isAirAt(int blockX, int blockY, int blockZ) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchAt(MonitorApi.IS_AIR_AT, blockX, blockY, blockZ);
        LevelChunkSection section = sectionFor(blockX, blockY, blockZ);
        if (section == null) return false;
        return BlockToken.isAir(LiveScan.tokenAtIndex(section, ((blockY & 15) << 8) | ((blockZ & 15) << 4) | (blockX & 15)));
    }

    public boolean isNonAirAt(int blockX, int blockY, int blockZ) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchAt(MonitorApi.IS_NON_AIR_AT, blockX, blockY, blockZ);
        LevelChunkSection section = sectionFor(blockX, blockY, blockZ);
        if (section == null) return false;
        return !BlockToken.isAir(LiveScan.tokenAtIndex(section, ((blockY & 15) << 8) | ((blockZ & 15) << 4) | (blockX & 15)));
    }

    private BlockMatcher matcherOf(WDCBlockFilter filter) {
        return filter.matcher();
    }

    private static final class NameMemo {
        private final GlobalBlockStateRegistry names;
        private int lastId = Integer.MIN_VALUE;
        private String lastName;

        NameMemo(GlobalBlockStateRegistry names) {
            this.names = names;
        }

        String of(int id) {
            if (id != lastId) {
                lastName = names.keyOf(id).blockId();
                lastId = id;
            }
            return lastName;
        }
    }

    private List<WDCBlockMatch> scanFind(BlockMatcher matcher) {
        if (chunk == null || matcher == null) return List.of();
        List<WDCBlockMatch> out = new ArrayList<>();
        NameMemo memo = new NameMemo(registry);
        LevelChunkSection[] sections = chunk.getSections();
        int minSection = chunk.getMinSection();
        ChunkSummary summary = summaryOrNull();
        long candidates = summary == null ? -1L : LiveSummary.sectionsOf(summary, matcher);
        for (int slot = 0; slot < sections.length; slot++) {
            if (summary != null && (candidates & (1L << slot)) == 0L) continue;
            LiveScan.visit(sections[slot], matcher, chunkX << 4, (minSection + slot) << 4, chunkZ << 4, (x, y, z, id) -> {
                out.add(new WDCBlockMatch(x, y, z, memo.of(id)));
                return true;
            });
        }
        return out;
    }

    private ChunkSummary summaryOrNull() {
        WDCChunkAttachment owner = attachment;
        return owner == null ? null : LiveSummary.ensure(owner);
    }

    private int summaryCountOfIds(int[] stateIds) {
        if (chunk == null || stateIds == null || stateIds.length == 0 || stateIds.length > 4) return -1;
        ChunkSummary summary = summaryOrNull();
        if (summary == null || summary.globalMask() != 0L) return -1;
        int total = 0;
        for (int i = 0; i < stateIds.length; i++) {
            int id = stateIds[i];
            boolean duplicate = false;
            for (int j = 0; j < i; j++) {
                if (stateIds[j] == id) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) total += summary.chunkCount(id);
        }
        return total;
    }

    private int scanCount(BlockMatcher matcher) {
        if (chunk == null || matcher == null) return 0;
        ChunkSummary summary = summaryOrNull();
        if (summary != null) return LiveSummary.countIn(summary, chunk.getSections(), matcher);
        int total = 0;
        for (LevelChunkSection section : chunk.getSections()) total += LiveScan.count(section, matcher);
        return total;
    }

    private boolean scanAny(BlockMatcher matcher) {
        if (chunk == null || matcher == null) return false;
        ChunkSummary summary = summaryOrNull();
        if (summary != null) return LiveSummary.hasIn(summary, chunk.getSections(), matcher);
        for (LevelChunkSection section : chunk.getSections()) {
            if (LiveScan.has(section, matcher)) return true;
        }
        return false;
    }

    public int scanBox(BlockMatcher matcher, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockVisitor visitor) {
        if (chunk == null || matcher == null || visitor == null) return 0;
        int lowX = Math.max(minX, chunkX << 4);
        int highX = Math.min(maxX, (chunkX << 4) + 15);
        int lowZ = Math.max(minZ, chunkZ << 4);
        int highZ = Math.min(maxZ, (chunkZ << 4) + 15);
        if (lowX > highX || lowZ > highZ) return 0;
        NameMemo memo = new NameMemo(registry);
        LevelChunkSection[] sections = chunk.getSections();
        int minSection = chunk.getMinSection();
        int visited = 0;
        ChunkSummary summary = summaryOrNull();
        long candidates = summary == null ? -1L : LiveSummary.sectionsOf(summary, matcher);
        for (int slot = 0; slot < sections.length; slot++) {
            if (summary != null && (candidates & (1L << slot)) == 0L) continue;
            int baseY = (minSection + slot) << 4;
            int lowY = Math.max(minY, baseY);
            int highY = Math.min(maxY, baseY + 15);
            if (lowY > highY) continue;
            int result = LiveScan.visit(sections[slot], matcher, chunkX << 4, baseY, chunkZ << 4,
                    lowX & 15, highX & 15, lowY - baseY, highY - baseY, lowZ & 15, highZ & 15,
                    (x, y, z, id) -> visitor.visit(x, y, z, id, memo.of(id)));
            if (result < 0) return -(visited - result);
            visited += result;
        }
        return visited;
    }

    public int scanAirBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockVisitor visitor) {
        if (chunk == null || visitor == null) return 0;
        int lowX = Math.max(minX, chunkX << 4);
        int highX = Math.min(maxX, (chunkX << 4) + 15);
        int lowZ = Math.max(minZ, chunkZ << 4);
        int highZ = Math.min(maxZ, (chunkZ << 4) + 15);
        if (lowX > highX || lowZ > highZ) return 0;
        NameMemo memo = new NameMemo(registry);
        LevelChunkSection[] sections = chunk.getSections();
        int minSection = chunk.getMinSection();
        int visited = 0;
        for (int slot = 0; slot < sections.length; slot++) {
            int baseY = (minSection + slot) << 4;
            int lowY = Math.max(minY, baseY);
            int highY = Math.min(maxY, baseY + 15);
            if (lowY > highY) continue;
            int result = LiveScan.visitAir(sections[slot], chunkX << 4, baseY, chunkZ << 4,
                    lowX & 15, highX & 15, lowY - baseY, highY - baseY, lowZ & 15, highZ & 15,
                    (x, y, z, id) -> visitor.visit(x, y, z, id, memo.of(id)));
            if (result < 0) return -(visited - result);
            visited += result;
        }
        return visited;
    }

    public int countAirBox(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        if (chunk == null) return 0;
        int lowX = Math.max(minX, chunkX << 4);
        int highX = Math.min(maxX, (chunkX << 4) + 15);
        int lowZ = Math.max(minZ, chunkZ << 4);
        int highZ = Math.min(maxZ, (chunkZ << 4) + 15);
        if (lowX > highX || lowZ > highZ) return 0;
        boolean fullColumn = lowX == (chunkX << 4) && highX == lowX + 15 && lowZ == (chunkZ << 4) && highZ == lowZ + 15;
        LevelChunkSection[] sections = chunk.getSections();
        int minSection = chunk.getMinSection();
        int total = 0;
        for (int slot = 0; slot < sections.length; slot++) {
            int baseY = (minSection + slot) << 4;
            int lowY = Math.max(minY, baseY);
            int highY = Math.min(maxY, baseY + 15);
            if (lowY > highY) continue;
            if (fullColumn && lowY == baseY && highY == baseY + 15) {
                total += LiveScan.countAir(sections[slot]);
                continue;
            }
            int[] counted = new int[1];
            LiveScan.visitAir(sections[slot], chunkX << 4, baseY, chunkZ << 4,
                    lowX & 15, highX & 15, lowY - baseY, highY - baseY, lowZ & 15, highZ & 15, (x, y, z, id) -> {
                        counted[0]++;
                        return true;
                    });
            total += counted[0];
        }
        return total;
    }

    public boolean hasAirBlock() {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.HAS_AIR_BLOCK, 0L);
        if (chunk == null) return false;
        for (LevelChunkSection section : chunk.getSections()) {
            if (LiveScan.hasAir(section)) return true;
        }
        return false;
    }

    public int countAirBlocks() {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.COUNT_AIR_BLOCKS, 0L);
        if (chunk == null) return 0;
        int total = 0;
        for (LevelChunkSection section : chunk.getSections()) total += LiveScan.countAir(section);
        return total;
    }

    public List<WDCBlockMatch> findAirBlocks() {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.FIND_AIR_BLOCKS, 0L);
        List<WDCBlockMatch> out = new ArrayList<>();
        scanAirBox(chunkX << 4, Integer.MIN_VALUE, chunkZ << 4, (chunkX << 4) + 15, Integer.MAX_VALUE, (chunkZ << 4) + 15, (x, y, z, stateId, blockId) -> {
            out.add(new WDCBlockMatch(x, y, z, blockId));
            return true;
        });
        return out;
    }

    public void visitAirBlocks(BlockVisitor visitor) {
        if (visitor == null) throw new IllegalArgumentException("visitor must not be null");
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.VISIT_AIR_BLOCKS, 0L);
        scanAirBox(chunkX << 4, Integer.MIN_VALUE, chunkZ << 4, (chunkX << 4) + 15, Integer.MAX_VALUE, (chunkZ << 4) + 15, visitor);
    }

    @FunctionalInterface
    public interface Region {
        boolean contains(int x, int y, int z);
    }

    public void tallyMaterials(int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int[] byOrdinal, Region region) {
        if (chunk == null) return;
        int lowX = Math.max(minX, chunkX << 4);
        int highX = Math.min(maxX, (chunkX << 4) + 15);
        int lowZ = Math.max(minZ, chunkZ << 4);
        int highZ = Math.min(maxZ, (chunkZ << 4) + 15);
        if (lowX > highX || lowZ > highZ) return;
        LevelChunkSection[] sections = chunk.getSections();
        int minSection = chunk.getMinSection();
        boolean full = lowX == (chunkX << 4) && highX == lowX + 15 && lowZ == (chunkZ << 4) && highZ == lowZ + 15 && region == null;
        for (int slot = 0; slot < sections.length; slot++) {
            int baseY = (minSection + slot) << 4;
            int lowY = Math.max(minY, baseY);
            int highY = Math.min(maxY, baseY + 15);
            if (lowY > highY) continue;
            if (full && lowY == baseY && highY == baseY + 15) {
                LiveScan.materialCounts(sections[slot], byOrdinal);
                continue;
            }
            GlobalBlockStateRegistry names = registry;
            LiveScan.visit(sections[slot], BlockMatcher.all(), chunkX << 4, baseY, chunkZ << 4,
                    lowX & 15, highX & 15, lowY - baseY, highY - baseY, lowZ & 15, highZ & 15, (x, y, z, id) -> {
                        if (region != null && !region.contains(x, y, z)) return true;
                        byOrdinal[names.materialTagOf(id).material().ordinal()]++;
                        return true;
                    });
        }
    }

    public List<WDCBlockMatch> findBlocks(WDCBlockFilter filter) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.FIND_BLOCKS, System.identityHashCode(filter));
        return scanFind(matcherOf(filter));
    }

    public List<WDCBlockMatch> findBlocks(BlockMatcher matcher) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.FIND_BLOCKS, System.identityHashCode(matcher));
        return scanFind(matcher);
    }

    public void visitBlocks(WDCBlockFilter filter, BlockVisitor visitor) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.VISIT_BLOCKS, System.identityHashCode(filter));
        visitBlocksInternal(matcherOf(filter), visitor);
    }

    public void visitBlocks(BlockMatcher matcher, BlockVisitor visitor) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.VISIT_BLOCKS, System.identityHashCode(matcher));
        visitBlocksInternal(matcher, visitor);
    }

    private void visitBlocksInternal(BlockMatcher matcher, BlockVisitor visitor) {
        if (visitor == null) throw new IllegalArgumentException("visitor must not be null");
        scanBox(matcher, chunkX << 4, Integer.MIN_VALUE, chunkZ << 4, (chunkX << 4) + 15, Integer.MAX_VALUE, (chunkZ << 4) + 15, visitor);
    }

    public boolean hasBlock(WDCBlockFilter filter) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.HAS_BLOCK, System.identityHashCode(filter));
        return scanAny(matcherOf(filter));
    }

    public boolean hasBlock(BlockMatcher matcher) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.HAS_BLOCK, System.identityHashCode(matcher));
        return scanAny(matcher);
    }

    public int countBlocks(WDCBlockFilter filter) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.COUNT_BLOCKS, System.identityHashCode(filter));
        return scanCount(matcherOf(filter));
    }

    public int countBlocks(BlockMatcher matcher) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.COUNT_BLOCKS, System.identityHashCode(matcher));
        return scanCount(matcher);
    }

    public List<WDCBlockMatch> findBlocksByTag(String tagId) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.FIND_BLOCKS_BY_TAG, WDCApiMonitor.textKey(tagId));
        return scanFind(BlockMatcher.ofTag(tagId, side));
    }

    public List<WDCBlockMatch> findBlocksByName(String blockId) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.FIND_BLOCKS_BY_NAME, WDCApiMonitor.textKey(blockId));
        return scanFind(BlockMatcher.ofBlock(blockId));
    }

    public List<WDCBlockMatch> findBlocksByStateId(int... stateIds) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.FIND_BLOCKS_BY_STATE_ID, stateIds == null ? 0L : stateIds.length);
        return scanFind(BlockMatcher.scratchOfStateIds(stateIds));
    }

    public int countBlocksByTag(String tagId) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.COUNT_BLOCKS_BY_TAG, WDCApiMonitor.textKey(tagId));
        return scanCount(BlockMatcher.ofTag(tagId, side));
    }

    public int countBlocksByName(String blockId) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.COUNT_BLOCKS_BY_NAME, WDCApiMonitor.textKey(blockId));
        return scanCount(BlockMatcher.ofBlock(blockId));
    }

    public int countBlocksByStateId(int... stateIds) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.COUNT_BLOCKS_BY_STATE_ID, stateIds == null ? 0L : stateIds.length);
        int direct = summaryCountOfIds(stateIds);
        return direct >= 0 ? direct : scanCount(BlockMatcher.scratchOfStateIds(stateIds));
    }

    public boolean hasBlockByTag(String tagId) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.HAS_BLOCK_BY_TAG, WDCApiMonitor.textKey(tagId));
        return scanAny(BlockMatcher.ofTag(tagId, side));
    }

    public boolean hasBlockByName(String blockId) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.HAS_BLOCK_BY_NAME, WDCApiMonitor.textKey(blockId));
        return scanAny(BlockMatcher.ofBlock(blockId));
    }

    public boolean hasBlockByStateId(int... stateIds) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchScan(MonitorApi.HAS_BLOCK_BY_STATE_ID, stateIds == null ? 0L : stateIds.length);
        int direct = summaryCountOfIds(stateIds);
        return direct >= 0 ? direct > 0 : scanAny(BlockMatcher.scratchOfStateIds(stateIds));
    }

    public boolean hasTagAt(int blockX, int blockY, int blockZ, WDCStateTag tag) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchAt(MonitorApi.HAS_TAG_AT, blockX, blockY, blockZ);
        if (chunk == null || tag == null) return false;
        int stateId = rawStateIdAt(blockX, blockY, blockZ);
        if (stateId == GlobalBlockStateRegistry.NULL_ID) return false;
        return (registry.tagMaskOf(stateId) & tag.bit()) != 0;
    }

    public WDCMaterial materialAt(int blockX, int blockY, int blockZ) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchAt(MonitorApi.MATERIAL_AT, blockX, blockY, blockZ);
        if (chunk == null) return WDCMaterial.UNKNOWN;
        int stateId = rawStateIdAt(blockX, blockY, blockZ);
        if (stateId == GlobalBlockStateRegistry.NULL_ID) return WDCMaterial.UNKNOWN;
        return WDCMaterial.from(registry.materialTagOf(stateId).material());
    }

    public WDCBlockInfo blockAt(int blockX, int blockY, int blockZ) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchAt(MonitorApi.BLOCK_AT, blockX, blockY, blockZ);
        if (chunk == null) return WDCBlockInfo.ABSENT;
        return WDCBlockInfos.of(registry, rawStateIdAt(blockX, blockY, blockZ));
    }

    public boolean matchesAt(int blockX, int blockY, int blockZ, WDCBlockFilter filter) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchAt(MonitorApi.MATCHES_AT, blockX, blockY, blockZ);
        if (chunk == null || filter == null) return false;
        int stateId = rawStateIdAt(blockX, blockY, blockZ);
        if (stateId == GlobalBlockStateRegistry.NULL_ID) return false;
        return filter.testStateCached(stateId, registry);
    }

    public boolean matchesAt(int blockX, int blockY, int blockZ, BlockMatcher matcher) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchAt(MonitorApi.MATCHES_AT, blockX, blockY, blockZ);
        if (chunk == null || matcher == null) return false;
        int stateId = rawStateIdAt(blockX, blockY, blockZ);
        return stateId != GlobalBlockStateRegistry.NULL_ID && matcher.matches(stateId);
    }

    private WDCWaterInfo rawWaterAt(int blockX, int blockY, int blockZ) {
        if (chunk == null) return WDCWaterInfo.NONE;
        LevelChunkSection section = sectionFor(blockX, blockY, blockZ);
        if (section == null) return WDCWaterInfo.NONE;
        int index = ((blockY & 15) << 8) | ((blockZ & 15) << 4) | (blockX & 15);
        int token = LiveScan.tokenAtIndex(section, index);
        if (!BlockToken.has(token, BlockToken.FLAG_HAS_FLUID)) return WDCWaterInfo.NONE;
        return WDCBlockInfos.waterOf(registry, BlockToken.globalIdOf(token));
    }

    public WDCWaterInfo waterAt(int blockX, int blockY, int blockZ) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchAt(MonitorApi.WATER_AT, blockX, blockY, blockZ);
        return rawWaterAt(blockX, blockY, blockZ);
    }

    public boolean isSubmerged(int blockX, int blockY, int blockZ) {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchAt(MonitorApi.IS_SUBMERGED, blockX, blockY, blockZ);
        return rawWaterAt(blockX, blockY, blockZ).isWater();
    }

    public WDCBiomeInfo biome() {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchChunk(MonitorApi.BIOME);
        if (chunk == null || level == null) return WDCBiomeInfo.NONE;
        BlockPos center = new BlockPos(chunk.getPos().getMiddleBlockX(), level.getSeaLevel(), chunk.getPos().getMiddleBlockZ());
        return BiomeIds.infoOf(level.getBiome(center));
    }

    public WDCHeightmap heightmap() {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchChunk(MonitorApi.HEIGHTMAP);
        WDCChunkAttachment owner = attachment;
        if (chunk == null || owner == null || owner.unloaded) return null;
        WDCHeightmap map = cachedHeightmap;
        if (map == null || !map.boundTo(owner)) {
            map = new WDCHeightmap(owner);
            cachedHeightmap = map;
        }
        return map;
    }

    public WDCColumn column() {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchChunk(MonitorApi.COLUMN);
        ColumnHeights heights = liveHeights();
        if (heights == null) return null;
        WDCColumn column = cachedColumn;
        if (column == null || !column.sharesHeights(heights)) {
            column = new WDCColumn(heights, registry);
            cachedColumn = column;
        }
        return column;
    }

    ColumnHeights liveHeights() {
        if (chunk == null) return null;
        WDCChunkAttachment owner = attachment;
        return owner == null ? null : LiveHeights.ensure(owner);
    }

    public WDCBlockIndex blockIndex() {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchChunk(MonitorApi.BLOCK_INDEX);
        return chunk == null ? null : new WDCBlockIndex(this);
    }

    public WDCSectionOccupancy occupancy() {
        WDCOps.query();
        if (WDCApiMonitor.enabled) watchChunk(MonitorApi.OCCUPANCY);
        return chunk == null ? null : new WDCSectionOccupancy(chunk);
    }
}

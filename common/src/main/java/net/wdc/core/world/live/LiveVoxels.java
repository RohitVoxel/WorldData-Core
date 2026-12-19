package net.wdc.core.world.live;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.wdc.core.api.request.BlockMatcher;
import net.wdc.core.world.storage.ColumnHeights;
import net.wdc.core.world.voxel.BiomePalette;
import net.wdc.core.world.voxel.StateTest;
import net.wdc.core.world.voxel.TallySink;
import net.wdc.core.world.voxel.VoxelSource;

public final class LiveVoxels implements VoxelSource {

    private final Level level;
    private final LiveStates states;
    private final int minY;
    private final int maxY;
    private final int airId;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private BiomePalette palette;
    private int chunkX = Integer.MIN_VALUE;
    private int chunkZ = Integer.MIN_VALUE;
    private LevelChunk chunk;
    private WDCChunkAttachment attachment;
    private LevelChunkSection[] sections;
    private int minSection;
    private ColumnHeights heights;
    private LevelChunkSection testSection;
    private BlockMatcher testMatcher;
    private boolean testResult;

    public LiveVoxels(Level level) {
        if (level == null) throw new IllegalArgumentException("level must not be null");
        this.level = level;
        this.states = LiveStates.get();
        this.minY = level.getMinBuildHeight();
        this.maxY = level.getMaxBuildHeight();
        this.airId = states.registry().defaultAirId();
    }

    private boolean select(int x, int z) {
        int cx = x >> 4;
        int cz = z >> 4;
        if (cx != chunkX || cz != chunkZ) {
            chunkX = cx;
            chunkZ = cz;
            heights = null;
            testSection = null;
            chunk = LiveLevels.chunkNow(level, cx, cz);
            if (chunk == null) {
                sections = null;
                attachment = null;
            } else {
                attachment = LiveLevels.attachmentOf(chunk);
                sections = chunk.getSections();
                minSection = chunk.getMinSection();
            }
        }
        return chunk != null;
    }

    private LevelChunkSection sectionAt(int y) {
        int slot = (y >> 4) - minSection;
        return slot < 0 || slot >= sections.length ? null : sections[slot];
    }

    @Override
    public int minY() {
        return minY;
    }

    @Override
    public int maxY() {
        return maxY;
    }

    @Override
    public int airStateId() {
        return airId;
    }

    @Override
    public boolean isLoaded(int x, int z) {
        return select(x, z);
    }

    @Override
    public int stateIdAt(int x, int y, int z) {
        if (y < minY || y >= maxY || !select(x, z)) return NULL_STATE;
        LevelChunkSection section = sectionAt(y);
        if (section == null) return NULL_STATE;
        return LiveScan.stateIdAt(section, x & 15, y & 15, z & 15);
    }

    @Override
    public int topY(int x, int z, int kind) {
        if (!select(x, z)) return UNKNOWN_HEIGHT;
        WDCChunkAttachment owner = attachment;
        if (owner != null && !owner.unloaded && VanillaHeights.serves(owner, kind)) {
            return VanillaHeights.read(chunk, kind, x & 15, z & 15);
        }
        ColumnHeights h = heights;
        if (h == null) {
            h = LiveHeights.ensure(owner);
            if (h == null) return UNKNOWN_HEIGHT;
            heights = h;
        }
        return h.get(kind, ((x & 15) << 4) | (z & 15));
    }

    @Override
    public boolean airOnly(int x, int y, int z) {
        if (y < minY || y >= maxY || !select(x, z)) return false;
        LevelChunkSection section = sectionAt(y);
        return section != null && section.hasOnlyAir();
    }

    @Override
    public boolean mayContain(int x, int y, int z, StateTest test) {
        if (y < minY || y >= maxY || !select(x, z)) return false;
        LevelChunkSection section = sectionAt(y);
        if (section == null) return false;
        if (!(test.handle() instanceof BlockMatcher matcher)) return true;
        if (section == testSection && matcher == testMatcher) return testResult;
        boolean result = LiveScan.has(section, matcher);
        testSection = section;
        testMatcher = matcher;
        testResult = result;
        return result;
    }

    @Override
    public boolean tallySection(int x, int y, int z, TallySink sink) {
        if (y < minY || y >= maxY || !select(x, z)) return false;
        LevelChunkSection section = sectionAt(y);
        if (section == null) return false;
        LiveScan.tally(section, sink);
        return true;
    }

    @Override
    public int skyLight(int x, int y, int z) {
        if (y < minY || y >= maxY || !select(x, z)) return -1;
        return level.getBrightness(LightLayer.SKY, cursor.set(x, y, z));
    }

    @Override
    public int blockLight(int x, int y, int z) {
        if (y < minY || y >= maxY || !select(x, z)) return -1;
        return level.getBrightness(LightLayer.BLOCK, cursor.set(x, y, z));
    }

    @Override
    public int biomeAt(int x, int y, int z) {
        if (!select(x, z)) return -1;
        Holder<Biome> holder = chunk.getNoiseBiome(x >> 2, y >> 2, z >> 2);
        if (holder == null) return -1;
        BiomePalette table = biomes();
        int index = table.find(holder);
        if (index < 0) index = table.add(holder, BiomeIds.idOrUnknown(holder));
        return index;
    }

    @Override
    public BiomePalette biomes() {
        if (palette == null) palette = new BiomePalette();
        return palette;
    }
}

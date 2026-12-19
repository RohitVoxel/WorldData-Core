package net.wdc.core.api.internal;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.wdc.core.api.request.WDCLightInfo;
import net.wdc.core.api.request.WDCLightResult;
import net.wdc.core.debug.WDCMetrics;
import net.wdc.core.world.live.LiveLevels;

public final class LiveLight {

    public static final int SECTION_BYTES = 2048;

    private LiveLight() {}

    public interface View {

        boolean loaded(int x, int y, int z);

        int sky(int x, int y, int z);

        int block(int x, int y, int z);

        int skyDarkening();
    }

    public static final int UNAVAILABLE_PACKED = -1;

    private static final WDCLightResult[] FLYWEIGHTS = new WDCLightResult[1 << 12];

    public static int pack(int sky, int block, int darkening, int effectiveSky, int combined) {
        return sky | (block << 4) | (darkening << 8) | (effectiveSky << 12) | (combined << 16);
    }

    public static int packed(View view, int x, int y, int z) {
        if (view == null || !view.loaded(x, y, z)) {
            WDCMetrics.increment(WDCMetrics.Counter.LIGHT_READ_UNLOADED);
            return UNAVAILABLE_PACKED;
        }
        int sky = view.sky(x, y, z);
        int block = view.block(x, y, z);
        int darkening = view.skyDarkening();
        int effectiveSky = SkyDarkening.effectiveSkyLight(sky, darkening);
        WDCMetrics.increment(WDCMetrics.Counter.LIGHT_READ_LIVE);
        return pack(sky, block, darkening, effectiveSky, Math.max(block, effectiveSky));
    }

    public static WDCLightResult resultOf(int packed) {
        if (packed < 0) return WDCLightResult.UNLOADED;
        int key = packed & 0xFFF;
        WDCLightResult cached = FLYWEIGHTS[key];
        if (cached != null) return cached;
        int sky = packed & 15;
        int block = (packed >> 4) & 15;
        int darkening = (packed >> 8) & 15;
        int effectiveSky = SkyDarkening.effectiveSkyLight(sky, darkening);
        WDCLightResult created = WDCLightResult.present(new WDCLightInfo(sky, block, darkening, effectiveSky, Math.max(block, effectiveSky)));
        FLYWEIGHTS[key] = created;
        return created;
    }

    public static WDCLightResult read(View view, int x, int y, int z) {
        return resultOf(packed(view, x, y, z));
    }

    public static byte[] copySection(Level level, LightLayer layer, int sectionX, int sectionY, int sectionZ) {
        if (level == null || layer == null) return null;
        LayerLightEventListener listener = level.getLightEngine().getLayerListener(layer);
        DataLayer data = listener.getDataLayerData(SectionPos.of(sectionX, sectionY, sectionZ));
        if (data == null || data.isEmpty()) return null;
        byte[] raw = data.getData();
        return raw == null || raw.length != SECTION_BYTES ? null : raw.clone();
    }

    public static int nibble(byte[] section, int localX, int localY, int localZ) {
        int index = (localY << 8) | (localZ << 4) | localX;
        int packed = section[index >> 1];
        return (index & 1) == 0 ? packed & 15 : (packed >> 4) & 15;
    }

    private static final ThreadLocal<BlockPos.MutableBlockPos> SCRATCH = ThreadLocal.withInitial(BlockPos.MutableBlockPos::new);
    private static final ThreadLocal<LevelDarkening> DARKENING = ThreadLocal.withInitial(LevelDarkening::new);

    public static int packed(Level level, int x, int y, int z) {
        if (level == null || level.isOutsideBuildHeight(y)) {
            WDCMetrics.increment(WDCMetrics.Counter.LIGHT_READ_UNLOADED);
            return UNAVAILABLE_PACKED;
        }
        BlockPos.MutableBlockPos pos = SCRATCH.get().set(x, y, z);
        if (!level.isLoaded(pos)) {
            WDCMetrics.increment(WDCMetrics.Counter.LIGHT_READ_UNLOADED);
            return UNAVAILABLE_PACKED;
        }
        LevelLightEngine engine = level.getLightEngine();
        int sky = engine.getLayerListener(LightLayer.SKY).getLightValue(pos);
        int block = engine.getLayerListener(LightLayer.BLOCK).getLightValue(pos);
        int darkening = DARKENING.get().of(level);
        int effectiveSky = SkyDarkening.effectiveSkyLight(sky, darkening);
        WDCMetrics.increment(WDCMetrics.Counter.LIGHT_READ_LIVE);
        return pack(sky, block, darkening, effectiveSky, Math.max(block, effectiveSky));
    }

    public static int batch(Level level, int[] positions, int count, int[] out) {
        if (level == null) {
            java.util.Arrays.fill(out, 0, count, UNAVAILABLE_PACKED);
            return 0;
        }
        LevelLightEngine engine = level.getLightEngine();
        LayerLightEventListener skyListener = engine.getLayerListener(LightLayer.SKY);
        LayerLightEventListener blockListener = engine.getLayerListener(LightLayer.BLOCK);
        int darkening = DARKENING.get().of(level);
        BlockPos.MutableBlockPos pos = SCRATCH.get();
        int minY = level.getMinBuildHeight();
        int maxY = level.getMaxBuildHeight();
        int loaded = 0;
        int lastSection = Integer.MIN_VALUE;
        long lastChunk = Long.MIN_VALUE;
        boolean chunkLoaded = false;
        DataLayer sky = null;
        DataLayer block = null;
        for (int i = 0; i < count; i++) {
            int x = positions[i * 3];
            int y = positions[i * 3 + 1];
            int z = positions[i * 3 + 2];
            if (y < minY || y >= maxY) {
                out[i] = UNAVAILABLE_PACKED;
                continue;
            }
            long chunkKey = ((long) (x >> 4) << 32) | ((z >> 4) & 0xFFFFFFFFL);
            if (chunkKey != lastChunk) {
                lastChunk = chunkKey;
                chunkLoaded = LiveLevels.chunkNow(level, x >> 4, z >> 4) != null;
                lastSection = Integer.MIN_VALUE;
            }
            if (!chunkLoaded) {
                out[i] = UNAVAILABLE_PACKED;
                continue;
            }
            int sectionY = y >> 4;
            if (sectionY != lastSection) {
                lastSection = sectionY;
                SectionPos section = SectionPos.of(x >> 4, sectionY, z >> 4);
                sky = skyListener.getDataLayerData(section);
                block = blockListener.getDataLayerData(section);
            }
            int skyValue;
            if (sky != null) {
                skyValue = sky.get(x & 15, y & 15, z & 15);
            } else {
                skyValue = skyListener.getLightValue(pos.set(x, y, z));
            }
            int blockValue;
            if (block != null) {
                blockValue = block.get(x & 15, y & 15, z & 15);
            } else {
                blockValue = blockListener.getLightValue(pos.set(x, y, z));
            }
            int effectiveSky = SkyDarkening.effectiveSkyLight(skyValue, darkening);
            out[i] = pack(skyValue, blockValue, darkening, effectiveSky, Math.max(blockValue, effectiveSky));
            loaded++;
        }
        WDCMetrics.add(WDCMetrics.Counter.LIGHT_READ_LIVE, loaded);
        return loaded;
    }

    public static int box(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, int[] out) {
        int sizeX = maxX - minX + 1;
        int sizeY = maxY - minY + 1;
        int sizeZ = maxZ - minZ + 1;
        if (level == null) {
            java.util.Arrays.fill(out, 0, sizeX * sizeY * sizeZ, UNAVAILABLE_PACKED);
            return 0;
        }
        LevelLightEngine engine = level.getLightEngine();
        LayerLightEventListener skyListener = engine.getLayerListener(LightLayer.SKY);
        LayerLightEventListener blockListener = engine.getLayerListener(LightLayer.BLOCK);
        int darkening = DARKENING.get().of(level);
        BlockPos.MutableBlockPos pos = SCRATCH.get();
        int buildMin = level.getMinBuildHeight();
        int buildMax = level.getMaxBuildHeight();
        int loaded = 0;
        for (int sectionZ = minZ >> 4; sectionZ <= maxZ >> 4; sectionZ++) {
            int fromZ = Math.max(minZ, sectionZ << 4);
            int toZ = Math.min(maxZ, (sectionZ << 4) + 15);
            for (int sectionX = minX >> 4; sectionX <= maxX >> 4; sectionX++) {
                int fromX = Math.max(minX, sectionX << 4);
                int toX = Math.min(maxX, (sectionX << 4) + 15);
                boolean chunkLoaded = LiveLevels.chunkNow(level, sectionX, sectionZ) != null;
                for (int sectionY = minY >> 4; sectionY <= maxY >> 4; sectionY++) {
                    int fromY = Math.max(minY, sectionY << 4);
                    int toY = Math.min(maxY, (sectionY << 4) + 15);
                    DataLayer sky = null;
                    DataLayer block = null;
                    boolean inBounds = chunkLoaded && fromY >= buildMin && toY < buildMax;
                    if (inBounds) {
                        SectionPos section = SectionPos.of(sectionX, sectionY, sectionZ);
                        sky = skyListener.getDataLayerData(section);
                        block = blockListener.getDataLayerData(section);
                    }
                    for (int y = fromY; y <= toY; y++) {
                        boolean live = chunkLoaded && y >= buildMin && y < buildMax;
                        for (int z = fromZ; z <= toZ; z++) {
                            int row = ((y - minY) * sizeZ + (z - minZ)) * sizeX - minX;
                            for (int x = fromX; x <= toX; x++) {
                                if (!live) {
                                    out[row + x] = UNAVAILABLE_PACKED;
                                    continue;
                                }
                                int skyValue = sky != null ? sky.get(x & 15, y & 15, z & 15) : skyListener.getLightValue(pos.set(x, y, z));
                                int blockValue = block != null ? block.get(x & 15, y & 15, z & 15) : blockListener.getLightValue(pos.set(x, y, z));
                                int effectiveSky = SkyDarkening.effectiveSkyLight(skyValue, darkening);
                                out[row + x] = pack(skyValue, blockValue, darkening, effectiveSky, Math.max(blockValue, effectiveSky));
                                loaded++;
                            }
                        }
                    }
                }
            }
        }
        WDCMetrics.add(WDCMetrics.Counter.LIGHT_READ_LIVE, loaded);
        return loaded;
    }

    public static final class LevelView implements View {

        private final BlockPos.MutableBlockPos scratch = new BlockPos.MutableBlockPos();
        private final LevelDarkening darkening = new LevelDarkening();
        private Level level;
        private LayerLightEventListener skyListener;
        private LayerLightEventListener blockListener;

        public LevelView bind(Level level) {
            if (this.level == level && skyListener != null) return this;
            this.level = level;
            LevelLightEngine engine = level.getLightEngine();
            skyListener = engine.getLayerListener(LightLayer.SKY);
            blockListener = engine.getLayerListener(LightLayer.BLOCK);
            return this;
        }

        @Override
        public boolean loaded(int x, int y, int z) {
            return level.isLoaded(scratch.set(x, y, z));
        }

        @Override
        public int sky(int x, int y, int z) {
            return skyListener.getLightValue(scratch.set(x, y, z));
        }

        @Override
        public int block(int x, int y, int z) {
            return blockListener.getLightValue(scratch.set(x, y, z));
        }

        @Override
        public int skyDarkening() {
            return darkening.of(level);
        }

        public void release() {
            level = null;
            skyListener = null;
            blockListener = null;
        }
    }
}

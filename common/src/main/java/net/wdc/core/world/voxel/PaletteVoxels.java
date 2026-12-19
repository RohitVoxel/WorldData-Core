package net.wdc.core.world.voxel;

import net.wdc.core.api.spatial.WDCRegionPalette;

public final class PaletteVoxels implements VoxelSource {

    private final WDCRegionPalette palette;
    private final int airId;

    public PaletteVoxels(WDCRegionPalette palette, int airId) {
        if (palette == null) throw new IllegalArgumentException("palette must not be null");
        this.palette = palette;
        this.airId = airId;
    }

    @Override
    public int minY() {
        return palette.originY();
    }

    @Override
    public int maxY() {
        return palette.originY() + palette.sizeY();
    }

    @Override
    public int airStateId() {
        return airId;
    }

    @Override
    public boolean isLoaded(int x, int z) {
        return x >= palette.originX() && x < palette.originX() + palette.sizeX() && z >= palette.originZ() && z < palette.originZ() + palette.sizeZ();
    }

    @Override
    public int stateIdAt(int x, int y, int z) {
        return palette.stateAt(x, y, z);
    }

    @Override
    public int topY(int x, int z, int kind) {
        return UNKNOWN_HEIGHT;
    }
}

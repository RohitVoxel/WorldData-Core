package net.wdc.core.world.voxel;

public interface VoxelSource {

    int NULL_STATE = -1;
    int UNKNOWN_HEIGHT = Integer.MIN_VALUE;

    int minY();

    int maxY();

    int airStateId();

    boolean isLoaded(int x, int z);

    int stateIdAt(int x, int y, int z);

    int topY(int x, int z, int kind);

    default boolean airOnly(int x, int y, int z) {
        return false;
    }

    default boolean mayContain(int x, int y, int z, StateTest test) {
        return isLoaded(x, z);
    }

    default boolean tallySection(int x, int y, int z, TallySink sink) {
        return false;
    }

    default int skyLight(int x, int y, int z) {
        return -1;
    }

    default int blockLight(int x, int y, int z) {
        return -1;
    }

    default int biomeAt(int x, int y, int z) {
        return -1;
    }

    default BiomePalette biomes() {
        return null;
    }
}

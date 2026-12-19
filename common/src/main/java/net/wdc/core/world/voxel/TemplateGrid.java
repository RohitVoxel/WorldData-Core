package net.wdc.core.world.voxel;

public final class TemplateGrid {

    private TemplateGrid() {}

    public static int index(int x, int y, int z, int sizeX, int sizeZ) {
        return (y * sizeZ + z) * sizeX + x;
    }

    public static int rotatedIndex(int x, int y, int z, int sizeX, int sizeZ) {
        int newX = sizeZ;
        int newZ = sizeX;
        int nx = sizeZ - 1 - z;
        int nz = x;
        return index(nx, y, nz, newX, newZ);
    }

    public static int mirroredIndex(int x, int y, int z, int sizeX, int sizeZ) {
        return index(sizeX - 1 - x, y, z, sizeX, sizeZ);
    }

    public static <T> T[] rotate(T[] cells, int sizeX, int sizeY, int sizeZ, T[] out) {
        for (int y = 0; y < sizeY; y++) {
            for (int z = 0; z < sizeZ; z++) {
                for (int x = 0; x < sizeX; x++) out[rotatedIndex(x, y, z, sizeX, sizeZ)] = cells[index(x, y, z, sizeX, sizeZ)];
            }
        }
        return out;
    }

    public static <T> T[] mirror(T[] cells, int sizeX, int sizeY, int sizeZ, T[] out) {
        for (int y = 0; y < sizeY; y++) {
            for (int z = 0; z < sizeZ; z++) {
                for (int x = 0; x < sizeX; x++) out[mirroredIndex(x, y, z, sizeX, sizeZ)] = cells[index(x, y, z, sizeX, sizeZ)];
            }
        }
        return out;
    }
}

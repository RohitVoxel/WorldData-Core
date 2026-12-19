package net.wdc.core.api.maps;

public record GridSize(int sizeX, int sizeY, int sizeZ, int originX, int originY, int originZ, int scale) {

    public static final GridSize EMPTY = new GridSize(0, 0, 0, 0, 0, 0, 1);

    public int cells() {
        return sizeX * sizeY * sizeZ;
    }

    public int index(int cellX, int cellY, int cellZ) {
        return (cellY * sizeZ + cellZ) * sizeX + cellX;
    }
}

package net.wdc.core.api.structures;

public record WDCStructureInfo(String structureId, int startChunkX, int startChunkZ, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {

    public boolean contains(int x, int y, int z) {
        return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }
}

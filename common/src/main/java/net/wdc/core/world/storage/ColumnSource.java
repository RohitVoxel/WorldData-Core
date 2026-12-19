package net.wdc.core.world.storage;

public interface ColumnSource {

    int minY();

    int sectionCount();

    int sectionMask(int slot);

    void sectionClasses(int slot, byte[] out);

    int classAt(int localX, int y, int localZ);
}

package net.wdc.core.world.section;

public interface StorageProbe {

    int wdc$writes();

    int wdc$rawAccesses();

    long[] wdc$words();
}

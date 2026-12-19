package net.wdc.core.world.voxel;

@FunctionalInterface
public interface TallySink {

    void add(int stateId, int count);
}

package net.wdc.core.api.spatial;

@FunctionalInterface
public interface DiffVisitor {

    boolean visit(int x, int y, int z, int stateA, int stateB);
}

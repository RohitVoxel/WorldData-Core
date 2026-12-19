package net.wdc.core.api.spatial;

@FunctionalInterface
public interface FloodVisitor {

    boolean visit(int x, int y, int z, int stateId, int depth);
}

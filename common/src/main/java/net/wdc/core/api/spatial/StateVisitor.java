package net.wdc.core.api.spatial;

@FunctionalInterface
public interface StateVisitor {

    boolean visit(int x, int y, int z, int stateId);
}

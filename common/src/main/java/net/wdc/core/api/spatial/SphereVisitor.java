package net.wdc.core.api.spatial;

@FunctionalInterface
public interface SphereVisitor {

    boolean visit(int x, int y, int z, int stateId, int distanceSquared);
}

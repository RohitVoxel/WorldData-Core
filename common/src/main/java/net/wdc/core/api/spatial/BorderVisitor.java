package net.wdc.core.api.spatial;

@FunctionalInterface
public interface BorderVisitor {

    boolean visit(int x, int y, int z, int stateIdA, int face, int stateIdB);
}

package net.wdc.core.api.blockentities;

@FunctionalInterface
public interface BlockEntityVisitor {

    boolean visit(int x, int y, int z, int stateId, String typeId);
}

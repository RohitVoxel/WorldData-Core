package net.wdc.core.api.maps;

@FunctionalInterface
public interface ExposedFaceVisitor {

    boolean visit(int x, int y, int z, int stateId, int faceMask);
}

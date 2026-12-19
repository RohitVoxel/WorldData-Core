package net.wdc.core.api.spatial;

@FunctionalInterface
public interface TemplateVisitor {

    boolean visit(int x, int y, int z, int orientation);
}

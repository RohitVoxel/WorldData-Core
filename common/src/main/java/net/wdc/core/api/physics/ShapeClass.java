package net.wdc.core.api.physics;

import net.wdc.core.world.storage.ClassTables;

public final class ShapeClass {

    public static final int EMPTY = ClassTables.SHAPE_EMPTY;
    public static final int FULL_CUBE = ClassTables.SHAPE_FULL_CUBE;
    public static final int PARTIAL = ClassTables.SHAPE_PARTIAL;
    public static final int DYNAMIC = ClassTables.SHAPE_DYNAMIC;

    private ShapeClass() {}

    public static int of(int tableValue) {
        return tableValue & ClassTables.SHAPE_MASK;
    }
}

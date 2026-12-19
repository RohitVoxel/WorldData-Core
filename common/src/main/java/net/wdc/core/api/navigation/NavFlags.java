package net.wdc.core.api.navigation;

public final class NavFlags {

    public static final int OPEN_DOORS = 1;
    public static final int PASS_DOORS = 2;
    public static final int FLOAT = 4;
    public static final int WALK_OVER_FENCES = 8;

    private NavFlags() {}

    public static boolean has(int flags, int flag) {
        return (flags & flag) != 0;
    }
}

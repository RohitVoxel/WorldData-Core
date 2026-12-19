package net.wdc.core.api.navigation;

public final class StepResult {

    public static final int OK = 0;
    public static final int NOT_ADJACENT = 1;
    public static final int UNLOADED = 2;
    public static final int TOO_HIGH = 3;
    public static final int TOO_DEEP = 4;
    public static final int NO_GROUND = 5;
    public static final int BLOCKED = 6;
    public static final int DANGER = 7;

    private StepResult() {}
}

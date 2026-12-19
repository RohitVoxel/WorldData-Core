package net.wdc.core.world.section;

public final class IntegrityPolicy {

    private static volatile boolean detectSilentRawWordEdits;
    private static volatile boolean autoDetectGetRawAccess = true;

    private IntegrityPolicy() {}

    public static boolean detectSilentRawWordEdits() {
        return detectSilentRawWordEdits;
    }

    public static boolean autoDetectGetRawAccess() {
        return autoDetectGetRawAccess;
    }

    public static void apply(boolean detectSilent, boolean detectGetRaw) {
        detectSilentRawWordEdits = detectSilent;
        autoDetectGetRawAccess = detectGetRaw;
    }
}

package net.wdc.core.redirect;

public final class ReadRedirect {

    private ReadRedirect() {}

    public static boolean enabled() {
        return false;
    }

    public static long toggles() {
        return 0L;
    }

    public static RedirectCounts lifetime() {
        return RedirectCounts.ZERO;
    }
}

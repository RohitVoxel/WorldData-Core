package net.wdc.core.debug.monitor;

import net.wdc.core.platform.WDCPlatform;

import java.nio.file.Path;
import java.util.Map;

public final class LoaderMods {

    private LoaderMods() {}

    public static void install() {
        WDCApiMonitor.installModLookup(new PathModLookup(LoaderMods::collect));
    }

    static Map<Path, String> collect() {
        return WDCPlatform.get().loadedMods();
    }
}

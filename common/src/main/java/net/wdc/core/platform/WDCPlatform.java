package net.wdc.core.platform;

import java.nio.file.Path;
import java.util.Map;
import java.util.ServiceLoader;

public interface WDCPlatform {

    Path configDirectory();

    Map<Path, String> loadedMods();

    static WDCPlatform get() {
        return Holder.INSTANCE;
    }

    final class Holder {

        private static final WDCPlatform INSTANCE = load();

        private Holder() {}

        private static WDCPlatform load() {
            ClassLoader loader = WDCPlatform.class.getClassLoader();
            return ServiceLoader.load(WDCPlatform.class, loader).findFirst().orElseThrow(
                    () -> new IllegalStateException("No WDCPlatform provider found: the loader module of WorldData Core is missing"));
        }
    }
}

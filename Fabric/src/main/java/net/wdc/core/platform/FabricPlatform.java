package net.wdc.core.platform;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.wdc.core.debug.monitor.PathModLookup;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class FabricPlatform implements WDCPlatform {

    @Override
    public Path configDirectory() {
        return FabricLoader.getInstance().getConfigDir();
    }

    @Override
    public Map<Path, String> loadedMods() {
        Map<Path, String> found = new HashMap<>();
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            String id = mod.getMetadata().getId();
            try {
                for (Path path : mod.getOrigin().getPaths()) {
                    Path normal = PathModLookup.normalize(path);
                    if (normal != null) found.putIfAbsent(normal, id);
                }
            } catch (RuntimeException unsupported) {
                continue;
            }
        }
        return found;
    }
}

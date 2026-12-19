package net.wdc.core.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.wdc.core.debug.monitor.WDCApiMonitor;
import net.wdc.core.platform.WDCPlatform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;

public final class WDCConfig {

    private static final Logger LOGGER = LoggerFactory.getLogger("WorldData/Config");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final String[] OBSOLETE_SECTIONS = {"acquire", "remote", "performance", "capacity", "budget", "hot"};

    private static volatile WDCConfig instance = new WDCConfig();

    public DebugConfig debug = new DebugConfig();
    public CommandsConfig commands = new CommandsConfig();
    public MonitorConfig monitor = new MonitorConfig();
    public SessionConfig session = new SessionConfig();
    public IntegrityConfig integrity = new IntegrityConfig();
    public int maxRegionSnapshotRadius = SnapshotLimits.DEFAULT_REGION_RADIUS;
    public int maxAcousticRayCount = ScanLimits.DEFAULT_ACOUSTIC_RAYS;
    public int maxPiercingHits = ScanLimits.DEFAULT_PIERCING_HITS;
    public int maxRaycastDistance = ScanLimits.DEFAULT_RAY_DISTANCE;
    public int maxScanRadius = ScanLimits.DEFAULT_SCAN_RADIUS;
    public int defaultFloodFillMaxVisited = ScanLimits.DEFAULT_FLOOD_VISITED;
    public int maxCaptureVolumeBlocks = ScanLimits.DEFAULT_CAPTURE_VOLUME;
    public int maxPipeTraceNodes = ScanLimits.DEFAULT_PIPE_NODES;
    public int maxLosBatchTargets = ScanLimits.DEFAULT_LOS_TARGETS;
    public int maxTerrainSearchRadius = ScanLimits.DEFAULT_TERRAIN_RADIUS;
    public int maxLocateRadiusChunks = ScanLimits.DEFAULT_LOCATE_RADIUS_CHUNKS;
    public int maxPathGridVolume = ScanLimits.DEFAULT_PATH_GRID_VOLUME;

    public static WDCConfig get() {
        return instance;
    }

    public static void load() {
        ensurePaths();
        Path file = path();
        if (Files.exists(file)) {
            try (var reader = Files.newBufferedReader(file)) {
                JsonElement root = JsonParser.parseReader(reader);
                List<String> obsolete = obsoleteSections(root);
                if (!obsolete.isEmpty()) {
                    LOGGER.info("WorldData: ignoring obsolete config section(s) {}; the chunk mirror, force-loading and remote chunk fetching were removed in 2.0 and the sections are dropped from the file now", obsolete);
                }
                WDCConfig loaded = GSON.fromJson(root, WDCConfig.class);
                instance = (loaded != null) ? loaded : new WDCConfig();
            } catch (IOException | RuntimeException e) {
                LOGGER.warn("WorldData: failed to read {}, using defaults — {}", CorePaths.CONFIG_FILE, e.getMessage());
                instance = new WDCConfig();
            }
        } else {
            instance = new WDCConfig();
        }
        if (instance.commands == null) instance.commands = new CommandsConfig();
        if (instance.commands.clamp()) {
            LOGGER.warn("WorldData: command permission levels in worlddata_core.json were outside 0..{} and were clamped", CommandsConfig.MAX_LEVEL);
        }
        if (instance.monitor == null) instance.monitor = new MonitorConfig();
        if (instance.monitor.clamp()) {
            LOGGER.warn("WorldData: monitor settings in worlddata_core.json were outside the allowed limits and were clamped");
        }
        WDCApiMonitor.applyConfig(instance.monitor);
        if (instance.session == null) instance.session = new SessionConfig();
        if (instance.debug == null) instance.debug = new DebugConfig();
        if (instance.integrity == null) instance.integrity = new IntegrityConfig();
        instance.integrity.apply();
        instance.maxRegionSnapshotRadius = SnapshotLimits.clamp(instance.maxRegionSnapshotRadius);
        instance.maxAcousticRayCount = ScanLimits.acousticRays(instance.maxAcousticRayCount);
        instance.maxPiercingHits = ScanLimits.piercingHits(instance.maxPiercingHits);
        instance.maxRaycastDistance = ScanLimits.rayDistance(instance.maxRaycastDistance);
        instance.maxScanRadius = ScanLimits.scanRadius(instance.maxScanRadius);
        instance.defaultFloodFillMaxVisited = ScanLimits.floodVisited(instance.defaultFloodFillMaxVisited);
        instance.maxCaptureVolumeBlocks = ScanLimits.captureVolume(instance.maxCaptureVolumeBlocks);
        instance.maxPipeTraceNodes = ScanLimits.pipeNodes(instance.maxPipeTraceNodes);
        instance.maxLosBatchTargets = ScanLimits.losTargets(instance.maxLosBatchTargets);
        instance.maxTerrainSearchRadius = ScanLimits.terrainRadius(instance.maxTerrainSearchRadius);
        instance.maxLocateRadiusChunks = ScanLimits.locateRadiusChunks(instance.maxLocateRadiusChunks);
        instance.maxPathGridVolume = ScanLimits.pathGridVolume(instance.maxPathGridVolume);
        save();
    }

    public static void ensurePaths() {
        if (!CorePaths.isInitialized()) CorePaths.init(platformConfigDirectory());
    }

    static List<String> obsoleteSections(JsonElement root) {
        List<String> found = new ArrayList<>();
        if (root == null || !root.isJsonObject()) return found;
        JsonObject object = root.getAsJsonObject();
        for (String section : OBSOLETE_SECTIONS) {
            if (object.has(section)) found.add(section);
        }
        return found;
    }

    public static void save() {
        Path file = path();
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        try {
            Files.createDirectories(file.getParent());
            try (var writer = Files.newBufferedWriter(tmp)) {
                GSON.toJson(instance, writer);
            }
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException notSupported) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            LOGGER.warn("WorldData: failed to write {} — {}", CorePaths.CONFIG_FILE, e.getMessage());
        }
    }

    private static Path path() {
        ensurePaths();
        return CorePaths.configFile();
    }

    private static Path platformConfigDirectory() {
        return WDCPlatform.get().configDirectory();
    }
}

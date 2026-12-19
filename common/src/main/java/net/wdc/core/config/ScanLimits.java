package net.wdc.core.config;

public final class ScanLimits {

    public static final int DEFAULT_ACOUSTIC_RAYS = 128;
    public static final int HARD_ACOUSTIC_RAYS = 1024;
    public static final int DEFAULT_PIERCING_HITS = 64;
    public static final int HARD_PIERCING_HITS = 1024;
    public static final int DEFAULT_RAY_DISTANCE = 512;
    public static final int HARD_RAY_DISTANCE = 4096;
    public static final int DEFAULT_SCAN_RADIUS = 64;
    public static final int HARD_SCAN_RADIUS = 128;
    public static final int DEFAULT_FLOOD_VISITED = 65536;
    public static final int HARD_FLOOD_VISITED = 1_048_576;
    public static final int DEFAULT_CAPTURE_VOLUME = 262_144;
    public static final int HARD_CAPTURE_VOLUME = 4_194_304;
    public static final int DEFAULT_PIPE_NODES = 65_536;
    public static final int HARD_PIPE_NODES = 1_048_576;
    public static final int DEFAULT_LOS_TARGETS = 256;
    public static final int HARD_LOS_TARGETS = 4096;
    public static final int DEFAULT_TERRAIN_RADIUS = 256;
    public static final int HARD_TERRAIN_RADIUS = 512;
    public static final int DEFAULT_PATH_GRID_VOLUME = 32_768;
    public static final int HARD_PATH_GRID_VOLUME = 1_048_576;
    public static final int DEFAULT_LOCATE_RADIUS_CHUNKS = 256;
    public static final int HARD_LOCATE_RADIUS_CHUNKS = 1024;

    private ScanLimits() {}

    private static int clamp(int value, int fallback, int hard) {
        if (value < 1) return fallback;
        return Math.min(value, hard);
    }

    public static int acousticRays(int value) {
        return clamp(value, DEFAULT_ACOUSTIC_RAYS, HARD_ACOUSTIC_RAYS);
    }

    public static int piercingHits(int value) {
        return clamp(value, DEFAULT_PIERCING_HITS, HARD_PIERCING_HITS);
    }

    public static int rayDistance(int value) {
        return clamp(value, DEFAULT_RAY_DISTANCE, HARD_RAY_DISTANCE);
    }

    public static int scanRadius(int value) {
        return clamp(value, DEFAULT_SCAN_RADIUS, HARD_SCAN_RADIUS);
    }

    public static int floodVisited(int value) {
        return clamp(value, DEFAULT_FLOOD_VISITED, HARD_FLOOD_VISITED);
    }

    public static int captureVolume(int value) {
        return clamp(value, DEFAULT_CAPTURE_VOLUME, HARD_CAPTURE_VOLUME);
    }

    public static int pipeNodes(int value) {
        return clamp(value, DEFAULT_PIPE_NODES, HARD_PIPE_NODES);
    }

    public static int losTargets(int value) {
        return clamp(value, DEFAULT_LOS_TARGETS, HARD_LOS_TARGETS);
    }

    public static int terrainRadius(int value) {
        return clamp(value, DEFAULT_TERRAIN_RADIUS, HARD_TERRAIN_RADIUS);
    }

    public static int pathGridVolume(int value) {
        return clamp(value, DEFAULT_PATH_GRID_VOLUME, HARD_PATH_GRID_VOLUME);
    }

    public static int locateRadiusChunks(int value) {
        return clamp(value, DEFAULT_LOCATE_RADIUS_CHUNKS, HARD_LOCATE_RADIUS_CHUNKS);
    }

    public static int maxBoxExtent(int radiusCap) {
        return radiusCap * 2 + 1;
    }
}

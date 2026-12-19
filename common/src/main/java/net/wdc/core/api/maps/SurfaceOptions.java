package net.wdc.core.api.maps;

public final class SurfaceOptions {

    public static final SurfaceOptions DEFAULT = new SurfaceOptions(true, true, true, true);
    public static final SurfaceOptions HEIGHTS_ONLY = new SurfaceOptions(true, false, false, false);

    public final boolean skipShortPlants;
    public final boolean includeSlopes;
    public final boolean includeBiome;
    public final boolean includeLight;

    public SurfaceOptions(boolean skipShortPlants, boolean includeSlopes, boolean includeBiome, boolean includeLight) {
        this.skipShortPlants = skipShortPlants;
        this.includeSlopes = includeSlopes;
        this.includeBiome = includeBiome;
        this.includeLight = includeLight;
    }
}

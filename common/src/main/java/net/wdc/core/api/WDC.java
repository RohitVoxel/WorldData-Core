package net.wdc.core.api;

import net.wdc.core.api.acoustics.AcousticsApi;
import net.wdc.core.api.capabilities.WDCCapability;
import net.wdc.core.api.blockentities.BlockEntitiesApi;
import net.wdc.core.api.environment.EnvironmentApi;
import net.wdc.core.api.navigation.NavigationApi;
import net.wdc.core.api.network.NetworkApi;
import net.wdc.core.api.physics.PhysicsApi;
import net.wdc.core.api.structures.StructuresApi;
import net.wdc.core.api.terrain.TerrainApi;
import net.wdc.core.api.maps.MapsApi;
import net.wdc.core.api.request.BlockMatcher;
import net.wdc.core.api.spatial.FluidsApi;
import net.wdc.core.api.spatial.PiercingHitBuffer;
import net.wdc.core.api.spatial.RaycastApi;
import net.wdc.core.api.spatial.RaycastResult;
import net.wdc.core.api.world.BiomesApi;
import net.wdc.core.api.capabilities.CapabilitiesApi;
import net.wdc.core.api.client.ClientApi;
import net.wdc.core.api.coords.CoordsApi;
import net.wdc.core.api.extensions.ExtensionRegistry;
import net.wdc.core.api.extensions.ExtensionRegistryProvider;
import net.wdc.core.api.internal.ClientApiRegistry;
import net.wdc.core.api.internal.WorldAuthority;
import net.wdc.core.api.internal.ClientFirstLightSource;
import net.wdc.core.api.internal.LightSource;
import net.wdc.core.api.internal.WorldStateSource;
import net.wdc.core.api.neighborhood.NeighborhoodApi;
import net.wdc.core.api.neighborhood.WDCNeighborhood;
import net.wdc.core.api.snapshot.SnapshotApi;
import net.wdc.core.api.snapshot.WDCChunkSnapshot;
import net.wdc.core.api.snapshot.WDCRegionSnapshot;
import net.wdc.core.api.request.BlocksApi;
import net.wdc.core.api.request.RequestsApi;
import net.wdc.core.api.spatial.SpatialApi;
import net.wdc.core.api.world.LightApi;
import net.wdc.core.api.world.WorldApi;
import net.wdc.core.api.versions.VersionsApi;
import net.wdc.core.world.live.PalettedAccess;
import net.wdc.core.world.storage.GlobalBlockStateRegistry;
import net.wdc.core.world.storage.GlobalBlockStateRegistryProvider;

import net.minecraft.world.level.Level;

import java.util.EnumSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

public final class WDC {

    private static volatile WorldStateSource serverWorldStateSource;
    private static volatile WorldStateSource testOverride;
    private static volatile LightSource serverLightSource;
    private static volatile LightSource lightTestOverride;
    private static volatile LightApi lightApi;
    private static volatile ClientFirstLightSource clientFirstLightSource;

    private WDC() {}

    public static WorldApi world() {
        return new WorldApi(resolveWorldStateSource());
    }

    public static LightApi light() {
        LightSource source = resolveLightSource();
        LightApi cached = lightApi;
        if (cached != null && cached.source() == source) return cached;
        LightApi created = new LightApi(source);
        lightApi = created;
        return created;
    }

    public static ClientApi client() {
        Object clientApi = ClientApiRegistry.getOrNull();
        if (clientApi == null) {
            throw new IllegalStateException("WDC.client() is only available on the client, or the client hasn't finished initializing yet");
        }
        return (ClientApi) clientApi;
    }

    private record RequestsBinding(GlobalBlockStateRegistry registry, RequestsApi requests, SpatialApi spatial, BlocksApi blocks) {}

    private static volatile RequestsBinding requestsBinding;
    private static final VersionsApi VERSIONS = new VersionsApi();
    private static final SnapshotApi SNAPSHOTS = new SnapshotApi();
    private static final NeighborhoodApi NEIGHBORHOOD = new NeighborhoodApi();
    private static final RaycastApi RAYS = new RaycastApi();
    private static final MapsApi MAPS = new MapsApi();
    private static final AcousticsApi ACOUSTICS = new AcousticsApi();
    private static final EnvironmentApi ENVIRONMENT = new EnvironmentApi();
    private static final BiomesApi BIOMES = new BiomesApi();
    private static final FluidsApi FLUIDS = new FluidsApi();
    private static final NetworkApi NETWORK = new NetworkApi();
    private static final TerrainApi TERRAIN = new TerrainApi();
    private static final StructuresApi STRUCTURES = new StructuresApi();
    private static final BlockEntitiesApi BLOCK_ENTITIES = new BlockEntitiesApi();
    private static final PhysicsApi PHYSICS = new PhysicsApi();
    private static final NavigationApi NAVIGATION = new NavigationApi();

    private static RequestsBinding binding() {
        GlobalBlockStateRegistry registry = GlobalBlockStateRegistryProvider.getOrCreate();
        RequestsBinding current = requestsBinding;
        if (current != null && current.registry == registry) return current;
        RequestsApi requests = new RequestsApi(registry);
        RequestsBinding created = new RequestsBinding(registry, requests,
                new SpatialApi(requests::chunk, requests::peek, registry), new BlocksApi(registry));
        requestsBinding = created;
        return created;
    }

    public static RequestsApi requests() {
        return binding().requests;
    }

    public static BlocksApi blocks() {
        return binding().blocks;
    }

    public static VersionsApi versions() {
        return VERSIONS;
    }

    public static SnapshotApi snapshots() {
        return SNAPSHOTS;
    }

    public static NeighborhoodApi neighborhood() {
        return NEIGHBORHOOD;
    }

    public static WDCChunkSnapshot snapshot(Level level, int chunkX, int chunkZ) {
        return SNAPSHOTS.snapshot(level, chunkX, chunkZ);
    }

    public static CompletableFuture<WDCChunkSnapshot> snapshotAsync(Level level, int chunkX, int chunkZ) {
        return SNAPSHOTS.snapshotAsync(level, chunkX, chunkZ);
    }

    public static WDCRegionSnapshot regionSnapshot(Level level, int centerChunkX, int centerChunkZ, int radius) {
        return SNAPSHOTS.regionSnapshot(level, centerChunkX, centerChunkZ, radius);
    }

    public static CompletableFuture<WDCRegionSnapshot> regionSnapshotAsync(Level level, int centerChunkX, int centerChunkZ, int radius) {
        return SNAPSHOTS.regionSnapshotAsync(level, centerChunkX, centerChunkZ, radius);
    }

    public static WDCNeighborhood neighborhood(Level level, int centerChunkX, int centerChunkZ) {
        return NEIGHBORHOOD.around(level, centerChunkX, centerChunkZ);
    }

    public static SpatialApi spatial() {
        return binding().spatial;
    }

    public static RaycastApi rays() {
        return RAYS;
    }

    public static MapsApi maps() {
        return MAPS;
    }

    public static AcousticsApi acoustics() {
        return ACOUSTICS;
    }

    public static EnvironmentApi environment() {
        return ENVIRONMENT;
    }

    public static BiomesApi biomes() {
        return BIOMES;
    }

    public static FluidsApi fluids() {
        return FLUIDS;
    }

    public static NetworkApi network() {
        return NETWORK;
    }

    public static TerrainApi terrain() {
        return TERRAIN;
    }

    public static StructuresApi structures() {
        return STRUCTURES;
    }

    public static BlockEntitiesApi blockEntities() {
        return BLOCK_ENTITIES;
    }

    public static PhysicsApi physics() {
        return PHYSICS;
    }

    public static NavigationApi navigation() {
        return NAVIGATION;
    }

    public static boolean raycast(Level level, double ox, double oy, double oz, double dx, double dy, double dz, double maxDistance,
                                  BlockMatcher stopOn, RaycastResult out) {
        return RAYS.raycast(level, ox, oy, oz, dx, dy, dz, maxDistance, stopOn, out);
    }

    public static boolean raycast(WDCRegionSnapshot region, double ox, double oy, double oz, double dx, double dy, double dz, double maxDistance,
                                  BlockMatcher stopOn, RaycastResult out) {
        return RAYS.raycast(region, ox, oy, oz, dx, dy, dz, maxDistance, stopOn, out);
    }

    public static int raycastPiercing(Level level, double ox, double oy, double oz, double dx, double dy, double dz, double maxDistance,
                                      BlockMatcher stopOn, BlockMatcher recordHits, int maxHits, PiercingHitBuffer out) {
        return RAYS.raycastPiercing(level, ox, oy, oz, dx, dy, dz, maxDistance, stopOn, recordHits, maxHits, out);
    }

    public static int raycastPiercing(WDCRegionSnapshot region, double ox, double oy, double oz, double dx, double dy, double dz, double maxDistance,
                                      BlockMatcher stopOn, BlockMatcher recordHits, int maxHits, PiercingHitBuffer out) {
        return RAYS.raycastPiercing(region, ox, oy, oz, dx, dy, dz, maxDistance, stopOn, recordHits, maxHits, out);
    }

    public static CapabilitiesApi capabilities() {
        Set<WDCCapability> available = EnumSet.noneOf(WDCCapability.class);
        available.add(WDCCapability.CHUNK_REQUESTS);
        available.add(WDCCapability.BLOCK_QUERIES);
        available.add(WDCCapability.WATER_DATA);
        available.add(WDCCapability.BIOME_DATA);
        available.add(WDCCapability.BLOCK_ACCESS);
        available.add(WDCCapability.HEIGHT_KINDS);
        available.add(WDCCapability.COLUMN_CACHE);
        available.add(WDCCapability.SPATIAL_QUERIES);
        available.add(WDCCapability.LIVE_READS);
        available.add(WDCCapability.VERSIONS);
        available.add(WDCCapability.SNAPSHOTS);
        available.add(WDCCapability.NEIGHBORHOOD);
        available.add(WDCCapability.RAYCAST);
        available.add(WDCCapability.MAPS);
        available.add(WDCCapability.ACOUSTICS);
        available.add(WDCCapability.ENVIRONMENT);
        available.add(WDCCapability.BUILDERS);
        available.add(WDCCapability.PATTERNS);
        available.add(WDCCapability.NETWORK);
        available.add(WDCCapability.TERRAIN);
        available.add(WDCCapability.STRUCTURES);
        available.add(WDCCapability.BLOCK_ENTITIES);
        available.add(WDCCapability.PHYSICS);
        available.add(WDCCapability.NAVIGATION);
        available.add(WDCCapability.MACHINE_GATES);
        available.add(WDCCapability.ASYNC_LOCATE);
        available.add(WDCCapability.WORKSTATIONS);
        available.add(WDCCapability.BLOCK_MATCHER);
        if (PalettedAccess.isAvailable()) available.add(WDCCapability.PALETTE_SCANS);
        available.add(WDCCapability.WORLD_STATE);
        available.add(WDCCapability.EXTENSION_REGISTRY);
        if (ClientApiRegistry.getOrNull() != null) {
            available.add(WDCCapability.CLIENT_STATE);
        }
        if (resolveLightSource() != LightSource.UNAVAILABLE) {
            available.add(WDCCapability.LIGHT_QUERY);
        }
        return new CapabilitiesApi(available);
    }

    public static CoordsApi coords() {
        return new CoordsApi();
    }

    public static ExtensionRegistry extensions() {
        return ExtensionRegistryProvider.getOrCreate();
    }

    public static void registerServerWorldStateSource(WorldStateSource source) {
        serverWorldStateSource = source;
    }

    public static void setWorldStateSourceForTesting(WorldStateSource source) {
        testOverride = source;
    }

    public static void registerServerLightSource(LightSource source) {
        serverLightSource = source;
    }

    public static void setLightSourceForTesting(LightSource source) {
        lightTestOverride = source;
    }

    private static WorldStateSource resolveWorldStateSource() {
        if (testOverride != null) return testOverride;
        if (WorldAuthority.isServerThread()) {
            WorldStateSource authoritative = serverWorldStateSource;
            if (authoritative != null) return authoritative;
        }
        if (ClientApiRegistry.getOrNull() != null) {
            WorldStateSource clientSource = ClientApiRegistry.currentWorldStateSource();
            if (clientSource != null) return clientSource;
        }
        WorldStateSource server = serverWorldStateSource;
        return server != null ? server : WorldStateSource.UNAVAILABLE;
    }

    private static LightSource resolveLightSource() {
        if (lightTestOverride != null) return lightTestOverride;
        if (WorldAuthority.isServerThread()) {
            LightSource authoritative = serverLightSource;
            if (authoritative != null) return authoritative;
        }
        LightSource client = ClientApiRegistry.getOrNull() != null ? ClientApiRegistry.currentLightSource() : null;
        LightSource fallback = serverLightSource;
        if (client != null && fallback != null) {
            ClientFirstLightSource combined = clientFirstLightSource;
            if (combined == null || !combined.uses(client, fallback)) {
                combined = new ClientFirstLightSource(client, fallback);
                clientFirstLightSource = combined;
            }
            return combined;
        }
        if (client != null) return client;
        LightSource server = serverLightSource;
        return server != null ? server : LightSource.UNAVAILABLE;
    }
}

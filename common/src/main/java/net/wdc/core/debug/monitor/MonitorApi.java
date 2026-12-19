package net.wdc.core.debug.monitor;

public enum MonitorApi {
    CHUNK(Group.ENTRY, "requests().chunk"),
    PEEK(Group.ENTRY, "requests().peek"),
    AVAILABILITY(Group.ENTRY, "requests().availability"),
    STATE_ID_AT(Group.POINT, "stateIdAt"),
    IS_PRESENT(Group.POINT, "isPresent"),
    IS_AIR_AT(Group.POINT, "isAirAt"),
    IS_NON_AIR_AT(Group.POINT, "isNonAirAt"),
    BLOCK_AT(Group.POINT, "blockAt"),
    MATERIAL_AT(Group.POINT, "materialAt"),
    WATER_AT(Group.POINT, "waterAt"),
    IS_SUBMERGED(Group.POINT, "isSubmerged"),
    HAS_TAG_AT(Group.POINT, "hasTagAt"),
    MATCHES_AT(Group.POINT, "matchesAt"),
    BIOME(Group.DERIVED, "biome"),
    HEIGHTMAP(Group.DERIVED, "heightmap"),
    COLUMN(Group.DERIVED, "column"),
    BLOCK_INDEX(Group.DERIVED, "blockIndex"),
    OCCUPANCY(Group.DERIVED, "occupancy"),
    RAW(Group.DERIVED, "raw"),
    FIND_BLOCKS(Group.SCAN, "findBlocks"),
    VISIT_BLOCKS(Group.SCAN, "visitBlocks"),
    HAS_BLOCK(Group.SCAN, "hasBlock"),
    COUNT_BLOCKS(Group.SCAN, "countBlocks"),
    HAS_AIR_BLOCK(Group.SCAN, "hasAirBlock"),
    COUNT_AIR_BLOCKS(Group.SCAN, "countAirBlocks"),
    FIND_AIR_BLOCKS(Group.SCAN, "findAirBlocks"),
    VISIT_AIR_BLOCKS(Group.SCAN, "visitAirBlocks"),
    FIND_BLOCKS_BY_TAG(Group.SCAN, "findBlocksByTag"),
    FIND_BLOCKS_BY_NAME(Group.SCAN, "findBlocksByName"),
    FIND_BLOCKS_BY_STATE_ID(Group.SCAN, "findBlocksByStateId"),
    COUNT_BLOCKS_BY_TAG(Group.SCAN, "countBlocksByTag"),
    COUNT_BLOCKS_BY_NAME(Group.SCAN, "countBlocksByName"),
    COUNT_BLOCKS_BY_STATE_ID(Group.SCAN, "countBlocksByStateId"),
    HAS_BLOCK_BY_TAG(Group.SCAN, "hasBlockByTag"),
    HAS_BLOCK_BY_NAME(Group.SCAN, "hasBlockByName"),
    HAS_BLOCK_BY_STATE_ID(Group.SCAN, "hasBlockByStateId"),
    SUMMARIZE_BOX(Group.SPATIAL, "spatial().summarizeBox"),
    SUMMARIZE_SPHERE(Group.SPATIAL, "spatial().summarizeSphere"),
    VISIT_BOX(Group.SPATIAL, "spatial().visitBox"),
    VISIT_SPHERE(Group.SPATIAL, "spatial().visitSphere"),
    VISIT_COLUMN(Group.SPATIAL, "spatial().visitColumn"),
    SPATIAL_HAS_AIR_BLOCK(Group.SPATIAL, "spatial().hasAirBlock"),
    SPATIAL_COUNT_AIR_BLOCKS(Group.SPATIAL, "spatial().countAirBlocks"),
    SPATIAL_FIND_AIR_BLOCKS(Group.SPATIAL, "spatial().findAirBlocks"),
    SPATIAL_VISIT_AIR_BLOCKS(Group.SPATIAL, "spatial().visitAirBlocks"),
    SAMPLE_GRID(Group.SPATIAL, "spatial().sampleGrid"),
    LIGHT_AT(Group.LIGHT, "light().lightAt"),
    LIGHT_READ(Group.LIGHT, "light().read"),
    LIGHT_PACKED_AT(Group.LIGHT, "light().lightPackedAt"),
    SKY_LIGHT_AT(Group.LIGHT, "light().skyLightAt"),
    BLOCK_LIGHT_AT(Group.LIGHT, "light().blockLightAt"),
    LIGHT_BATCH_PACKED(Group.LIGHT, "light().batchPacked"),
    LIGHT_READ_BOX(Group.LIGHT, "light().readBox"),
    WORLD_SNAPSHOT(Group.WORLD, "world().snapshot"),
    STATE_ID_OF(Group.BLOCKS, "blocks().stateIdOf"),
    STATE_IDS_OF_BLOCK(Group.BLOCKS, "blocks().stateIdsOfBlock"),
    STATE_IDS_OF_TAG(Group.BLOCKS, "blocks().stateIdsOfTag"),
    BLOCK_INFO(Group.BLOCKS, "blocks().info"),
    BLOCK_ID_OF(Group.BLOCKS, "blocks().blockIdOf"),
    PROPERTIES_OF(Group.BLOCKS, "blocks().propertiesOf"),
    HAS_TAG(Group.BLOCKS, "blocks().hasTag"),
    RAYCAST(Group.RAYCAST, "rays().raycast"),
    RAYCAST_PIERCING(Group.RAYCAST, "rays().raycastPiercing"),
    CHUNK_SURFACE(Group.MAPS, "maps().chunkSurface"),
    CHUNK_SLICE(Group.MAPS, "maps().chunkSlice"),
    SLICE_STATES(Group.MAPS, "maps().sliceStates"),
    HEIGHT_GRID(Group.MAPS, "maps().heightGrid"),
    SAMPLE_LINE(Group.MAPS, "maps().sampleLine"),
    VISIT_EXPOSED_FACES(Group.MAPS, "maps().visitExposedFaces"),
    DOWNSAMPLE(Group.MAPS, "maps().downsample"),
    DOWNSAMPLE_HEIGHTS(Group.MAPS, "maps().downsampleHeights"),
    PROBE_ROOM(Group.ACOUSTICS, "acoustics().probeRoom"),
    TRACE_OCCLUSION(Group.ACOUSTICS, "acoustics().traceOcclusion"),
    SURROUNDINGS(Group.ENVIRONMENT, "environment().surroundings"),
    PRECIPITATION_GRID(Group.ENVIRONMENT, "environment().precipitationSurfaceGrid"),
    CAVE_CHECK(Group.ENVIRONMENT, "environment().caveCheck"),
    MEASURE_ENCLOSURE(Group.ENVIRONMENT, "environment().measureEnclosure"),
    SKY_EXPOSURE(Group.ENVIRONMENT, "environment().skyExposure"),
    IS_INDOORS(Group.ENVIRONMENT, "environment().isIndoors"),
    SCAN_SPHERE_NEAREST_FIRST(Group.SPATIAL, "spatial().scanSphereNearestFirst"),
    FIND_BORDER_TRANSITIONS(Group.SPATIAL, "spatial().findBorderTransitions"),
    COMPOSITION(Group.SPATIAL, "spatial().composition"),
    BIOME_ID_AT(Group.BIOMES, "biomes().biomeIdAt"),
    BIOME_INFO_AT(Group.BIOMES, "biomes().biomeAt"),
    READ_QUARTS(Group.BIOMES, "biomes().readQuarts"),
    FLUID_AT(Group.FLUIDS, "fluids().fluidAt"),
    WATER_COLUMN(Group.FLUIDS, "fluids().waterColumn"),
    FLUID_COUNTS(Group.FLUIDS, "fluids().fluidCounts"),
    DIFF(Group.SPATIAL, "spatial().diff"),
    TALLY_MATERIALS(Group.SPATIAL, "spatial().tallyMaterials"),
    FIND_NEXT_MATCHING(Group.SPATIAL, "spatial().findNextMatching"),
    RESUMABLE_CURSOR(Group.SPATIAL, "spatial().resumableCursor"),
    ADVANCE_CURSOR(Group.SPATIAL, "spatial().advanceCursor"),
    SCAN_SHAPE(Group.SPATIAL, "spatial().scanShape"),
    CAPTURE_REGION_PALETTE(Group.SPATIAL, "spatial().captureRegionPalette"),
    FLOOD_FILL(Group.SPATIAL, "spatial().floodFill"),
    FLOOD_FILL_VEIN(Group.SPATIAL, "spatial().floodFillVein"),
    FIND_FLUID_DRAIN_ORDER(Group.SPATIAL, "spatial().findFluidDrainOrder"),
    SCAN_CONNECTED_STRUCTURE(Group.SPATIAL, "spatial().scanConnectedStructure"),
    MATCH_TEMPLATE(Group.SPATIAL, "spatial().matchTemplate"),
    MATCH_PATTERN_ROTATED(Group.SPATIAL, "spatial().matchPatternRotated"),
    WEIGHTED_AURA_SCORE(Group.SPATIAL, "spatial().weightedAuraScore"),
    CHECK_SYMMETRY(Group.SPATIAL, "spatial().checkSymmetry"),
    VISIT_BOX_SHELL(Group.SPATIAL, "spatial().visitBoxShell"),
    VALIDATE_CUBOID(Group.SPATIAL, "spatial().validateCuboid"),
    AUDIT_REGION_IMMOVABLES(Group.SPATIAL, "spatial().auditRegionImmovables"),
    FIND_SPAWN_CANDIDATES(Group.SPATIAL, "spatial().findSpawnCandidates"),
    CHECK_LINE_OF_SIGHT_BATCH(Group.SPATIAL, "spatial().checkLineOfSightBatch"),
    TRACE_PIPE_TOPOLOGY(Group.NETWORK, "network().tracePipeTopology"),
    SHORTEST_PIPE_PATH(Group.NETWORK, "network().shortestPipePath"),
    CLASSIFY_ZONE(Group.TERRAIN, "terrain().classifyZone"),
    ANALYZE_FOOTPRINT(Group.TERRAIN, "terrain().analyzeFootprint"),
    FIND_FLAT_SITE(Group.TERRAIN, "terrain().findFlatSite"),
    CHECK_BOX_CLEARANCE(Group.TERRAIN, "terrain().checkBoxClearance"),
    FIND_SURFACE(Group.TERRAIN, "terrain().findSurface"),
    FIND_SAFE_SPOT(Group.TERRAIN, "terrain().findSafeSpot"),
    FIND_LOADED_IN_RADIUS(Group.STRUCTURES, "structures().findLoadedInRadius"),
    BLOCK_ENTITIES_FIND_IN_BOX(Group.BLOCK_ENTITIES, "blockEntities().findInBox"),
    BLOCK_ENTITIES_COUNT_IN_CHUNK(Group.BLOCK_ENTITIES, "blockEntities().countInChunk"),
    BLOCK_ENTITIES_COUNT_BY_TYPE_IN_BOX(Group.BLOCK_ENTITIES, "blockEntities().countByTypeInBox"),
    COLLECT_BOX_COLLIDERS(Group.PHYSICS, "physics().collectBoxColliders"),
    SAMPLE_BUOYANCY(Group.PHYSICS, "physics().sampleBuoyancy"),
    FIND_GROUND_SUPPORT(Group.PHYSICS, "physics().findGroundSupport"),
    TRACE_BLAST_RAYS(Group.PHYSICS, "physics().traceBlastRays"),
    CLASSIFY_NODE(Group.NAVIGATION, "navigation().classifyNode"),
    CLASSIFY_NODE_MASK(Group.NAVIGATION, "navigation().classifyNodeMask"),
    FILL_PATH_GRID(Group.NAVIGATION, "navigation().fillPathGrid"),
    CAN_STEP_BETWEEN(Group.NAVIGATION, "navigation().canStepBetween"),
    FIND_WORK_TARGETS_IF_CHANGED(Group.SPATIAL, "spatial().findWorkTargetsIfChanged"),
    FIND_WORKSTATIONS_IN_RADIUS(Group.SPATIAL, "spatial().findWorkstationsInRadius"),
    SOLAR_EXPOSURE(Group.ENVIRONMENT, "environment().solarExposure"),
    MEASURE_POOL(Group.FLUIDS, "fluids().measurePool"),
    STRUCTURES_LOCATE_ASYNC(Group.STRUCTURES, "structures().locateAsync"),
    BIOMES_LOCATE_ASYNC(Group.BIOMES, "biomes().locateAsync");

    public enum Group {
        ENTRY("chunk entry"),
        POINT("point read"),
        DERIVED("derived layer"),
        SCAN("filter scan"),
        SPATIAL("spatial"),
        LIGHT("light"),
        WORLD("world"),
        BLOCKS("block lookup"),
        RAYCAST("raycast"),
        MAPS("maps"),
        ACOUSTICS("acoustics"),
        ENVIRONMENT("environment"),
        BIOMES("biomes"),
        FLUIDS("fluids"),
        NETWORK("network"),
        TERRAIN("terrain"),
        STRUCTURES("structures"),
        BLOCK_ENTITIES("block entities"),
        PHYSICS("physics"),
        NAVIGATION("navigation");

        private final String label;

        Group(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public static final int COUNT = values().length;

    private static final MonitorApi[] ALL = values();

    private final Group group;
    private final String label;

    MonitorApi(Group group, String label) {
        this.group = group;
        this.label = label;
    }

    public Group group() {
        return group;
    }

    public String label() {
        return label;
    }

    public static MonitorApi of(int ordinal) {
        return ALL[ordinal];
    }
}

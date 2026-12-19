package com.example.yourmod.worlddata;

// ============================================================================================
// WorldDataFacade - drop-in bridge to WorldData Core (WDC) for mod authors.
//
// HOW TO USE
//   1. Copy this file into your mod and CHANGE THE PACKAGE LINE above to a package of your own
//      (for example com.yourname.yourmod.worlddata). Relocating it is mandatory: if two mods ship
//      this class under the same package name, only one copy would be loaded by the game.
//   2. Do not add WorldData Core as a compile dependency. This file has no net.wdc.core imports;
//      it finds WDC at game start through reflection and binds method handles once.
//   3. Call the static methods below from the thread that owns the level (server thread for a
//      ServerLevel, client thread for a ClientLevel). Every method works with or without WDC:
//      when WDC is missing, too old, or a binding fails, the method silently uses the vanilla code
//      written in the same method.
//   4. Calls with no vanilla equivalent (version stamps, changed-section masks, canStepBetween)
//      return a documented "assume changed" or "unsupported" answer when WDC is missing.
//
// Written for Minecraft 1.21.1 with Mojang mappings and WorldData Core API 2.x.
// ============================================================================================

import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

public final class WorldDataFacade {

    private WorldDataFacade() {}

    public static final int NO_HEIGHT = Integer.MIN_VALUE;
    public static final int STEP_UNSUPPORTED = -1;
    public static final int STEP_OK = 0;
    public static final int NAV_UNLOADED = 63;

    // Path classes returned by classifyNode / fillPathGrid. Same numbering as WDC's PathClass,
    // one name per vanilla PathType. Use navName(int) for a readable name.
    public static final int NAV_UNKNOWN = 0;
    public static final int NAV_BLOCKED = 1;
    public static final int NAV_OPEN = 2;
    public static final int NAV_WALKABLE = 3;
    public static final int NAV_WALKABLE_DOOR = 4;
    public static final int NAV_WATER = 10;
    public static final int NAV_LAVA = 9;
    public static final int NAV_FENCE = 8;

    private static final String[] NAV_NAMES = {"UNKNOWN", "BLOCKED", "OPEN", "WALKABLE", "WALKABLE_DOOR", "TRAPDOOR", "POWDER_SNOW", "DANGER_POWDER_SNOW",
            "FENCE", "LAVA", "WATER", "WATER_BORDER", "RAIL", "UNPASSABLE_RAIL", "DANGER_FIRE", "DAMAGE_FIRE", "DANGER_OTHER", "DAMAGE_OTHER",
            "DOOR_OPEN", "DOOR_WOOD_CLOSED", "DOOR_IRON_CLOSED", "BREACH", "LEAVES", "STICKY_HONEY", "COCOA", "DAMAGE_CAUTIOUS", "DANGER_TRAPDOOR", "CUSTOM"};

    public static final int NAV_FLAG_OPEN_DOORS = 1;
    public static final int NAV_FLAG_PASS_DOORS = 2;

    public enum HeightType {
        WORLD_SURFACE(Heightmap.Types.WORLD_SURFACE),
        OCEAN_FLOOR(Heightmap.Types.OCEAN_FLOOR),
        MOTION_BLOCKING(Heightmap.Types.MOTION_BLOCKING),
        MOTION_BLOCKING_NO_LEAVES(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES);

        final Heightmap.Types vanilla;

        HeightType(Heightmap.Types vanilla) {
            this.vanilla = vanilla;
        }
    }

    public record RayHit(BlockPos pos, Direction face, Vec3 point, double distance) {}

    public static final class Colliders {
        public int count;
        public double[] boxes = new double[6 * 32];

        void add(double x1, double y1, double z1, double x2, double y2, double z2) {
            if (count * 6 == boxes.length) boxes = java.util.Arrays.copyOf(boxes, boxes.length * 2);
            int at = count++ * 6;
            boxes[at] = x1;
            boxes[at + 1] = y1;
            boxes[at + 2] = z1;
            boxes[at + 3] = x2;
            boxes[at + 4] = y2;
            boxes[at + 5] = z2;
        }

        public AABB box(int index) {
            int at = index * 6;
            return new AABB(boxes[at], boxes[at + 1], boxes[at + 2], boxes[at + 3], boxes[at + 4], boxes[at + 5]);
        }
    }

    public record Buoyancy(double waterRatio, double lavaRatio, double submergedRatio, boolean hasWater, boolean hasLava, double waterSurfaceY) {}

    public record Blast(int rays, List<BlockPos> destroyed) {}

    public record PoolInfo(int cells, int sources, double surfaceY, boolean capped) {}

    public record WorkTargets(boolean changed, List<BlockPos> positions) {}

    public record Workstation(BlockPos pos, String professionId, String poiTypeId) {}

    public enum LocateStatus { FOUND, NOT_FOUND, CANCELLED, UNKNOWN_TARGET, UNAVAILABLE, FAILED }

    public record Located(LocateStatus status, String foundId, BlockPos pos, double distance, boolean exact, String message) {
        static Located of(LocateStatus status, String message) {
            return new Located(status, null, null, Double.NaN, false, message);
        }
    }

    // ------------------------------------------------------------------------------------------
    // Boot-time binding. Everything below runs once when this class loads.
    // ------------------------------------------------------------------------------------------

    private static final class Wdc {

        static final ClassLoader LOADER = WorldDataFacade.class.getClassLoader();
        static final MethodHandles.Lookup LOOKUP = MethodHandles.publicLookup();
        static final Class<?> ROOT = load("net.wdc.core.api.WDC");
        static final List<String> FAILED = new ArrayList<>();

        static Class<?> load(String name) {
            try {
                return Class.forName(name, false, LOADER);
            } catch (Throwable first) {
                try {
                    ClassLoader context = Thread.currentThread().getContextClassLoader();
                    return context == null ? null : Class.forName(name, false, context);
                } catch (Throwable second) {
                    return null;
                }
            }
        }

        static Method find(Class<?> owner, String name, int count) {
            Method any = null;
            for (Method m : owner.getMethods()) {
                if (!m.getName().equals(name) || m.getParameterCount() != count) continue;
                Class<?>[] p = m.getParameterTypes();
                if (p.length > 0 && p[0].getName().equals("net.minecraft.world.level.Level")) return m;
                if (any == null) any = m;
            }
            return any;
        }

        static MethodHandle adapt(MethodHandle h) {
            MethodType t = h.type();
            Class<?>[] params = new Class<?>[t.parameterCount()];
            for (int i = 0; i < params.length; i++) params[i] = keep(t.parameterType(i));
            return h.asType(MethodType.methodType(keep(t.returnType()), params));
        }

        static Class<?> keep(Class<?> c) {
            if (c.isPrimitive() || c == void.class) return c;
            String n = c.getName();
            return n.startsWith("java.") || n.startsWith("net.minecraft.") || n.startsWith("[") ? c : Object.class;
        }

        static MethodHandle fail(String what, Throwable cause) {
            if (ROOT == null) return null;
            FAILED.add(what + (cause == null ? "" : " (" + cause.getClass().getSimpleName() + ")"));
            return null;
        }

        static MethodHandle method(String accessor, String name, int count) {
            if (ROOT == null) return null;
            try {
                Object target = accessor.isEmpty() ? null : ROOT.getMethod(accessor).invoke(null);
                Method m = find(target == null ? ROOT : target.getClass(), name, count);
                if (m == null) return fail(accessor + "." + name, null);
                MethodHandle h = LOOKUP.unreflect(m);
                if (!Modifier.isStatic(m.getModifiers())) h = h.bindTo(target);
                return adapt(h);
            } catch (Throwable t) {
                return fail(accessor + "." + name, t);
            }
        }

        static MethodHandle statik(String className, String name, int count) {
            Class<?> c = load(className);
            if (c == null) return fail(className, null);
            try {
                Method m = find(c, name, count);
                return m == null ? fail(className + "." + name, null) : adapt(LOOKUP.unreflect(m));
            } catch (Throwable t) {
                return fail(className + "." + name, t);
            }
        }

        static MethodHandle virtual(String className, String name, int count) {
            Class<?> c = load(className);
            if (c == null) return fail(className, null);
            try {
                Method m = find(c, name, count);
                return m == null ? fail(className + "." + name, null) : adapt(LOOKUP.unreflect(m));
            } catch (Throwable t) {
                return fail(className + "." + name, t);
            }
        }

        static MethodHandle ctor(String className) {
            Class<?> c = load(className);
            if (c == null) return fail(className, null);
            try {
                return adapt(LOOKUP.findConstructor(c, MethodType.methodType(void.class)));
            } catch (Throwable t) {
                return fail(className + ".<init>", t);
            }
        }

        static MethodHandle getter(String className, String field) {
            Class<?> c = load(className);
            if (c == null) return fail(className, null);
            try {
                return adapt(LOOKUP.findGetter(c, field, c.getField(field).getType()));
            } catch (Throwable t) {
                return fail(className + "." + field, t);
            }
        }

        static Object constant(String className, String field) {
            Class<?> c = load(className);
            if (c == null) return null;
            try {
                return c.getField(field).get(null);
            } catch (Throwable t) {
                fail(className + "." + field, t);
                return null;
            }
        }

        static Object enumConstant(String className, String name) {
            return constant(className, name);
        }

        static Object create(MethodHandle constructor) {
            try {
                return (Object) constructor.invokeExact();
            } catch (Throwable t) {
                return null;
            }
        }
    }

    private static final String API = "net.wdc.core.api.";

    // WDC.capabilities / WDCApiVersion: tells you which WDC is installed.
    // Replaces: nothing in vanilla - it is how a mod learns whether the fast path exists.
    private static final MethodHandle H_VERSION = Wdc.statik(API + "WDCApiVersion", "asString", 0);

    // WDC.spatial().findNextMatching: one scan over a box that reads each section's palette first and only walks sections that
    // can contain the block. Replaces: three nested loops calling level.getBlockState(pos).is(block).
    private static final MethodHandle H_FIND_NEXT = Wdc.method("spatial", "findNextMatching", 10);
    private static final MethodHandle H_NEXT_NEW = Wdc.ctor(API + "spatial.NextMatch");
    private static final MethodHandle H_NEXT_FOUND = Wdc.getter(API + "spatial.NextMatch", "found");
    private static final MethodHandle H_NEXT_X = Wdc.getter(API + "spatial.NextMatch", "x");
    private static final MethodHandle H_NEXT_Y = Wdc.getter(API + "spatial.NextMatch", "y");
    private static final MethodHandle H_NEXT_Z = Wdc.getter(API + "spatial.NextMatch", "z");

    // BlockMatcher.ofBlock: a compiled, interned bit set of every state of a block id. Replaces: BlockState.is(block) in a loop.
    private static final MethodHandle H_MATCH_BLOCK = Wdc.statik(API + "request.BlockMatcher", "ofBlock", 1);
    private static final MethodHandle H_MATCH_SOLID = Wdc.statik(API + "request.BlockMatcher", "solid", 0);

    // WDC.blockEntities().countInChunk / countByTypeInBox: read the size of the chunk's block entity map, or one pass over it.
    // Replaces: iterating chunk.getBlockEntities() or scanning every block for hasBlockEntity().
    private static final MethodHandle H_BE_CHUNK = Wdc.method("blockEntities", "countInChunk", 3);
    private static final MethodHandle H_BE_TYPE = Wdc.method("blockEntities", "countByTypeInBox", 8);

    // WDC.neighborhood(level, cx, cz).topY: height read from Minecraft's own heightmaps for a loaded chunk.
    // Replaces: level.getHeight(Heightmap.Types, x, z) - 1 (which can force a chunk to load).
    private static final MethodHandle H_NEIGHBORHOOD = Wdc.method("", "neighborhood", 3);
    private static final MethodHandle H_TOP_Y = Wdc.virtual(API + "neighborhood.WDCNeighborhood", "topY", 3);
    private static final Object UNKNOWN_HEIGHT = Wdc.constant(API + "neighborhood.WDCNeighborhood", "UNKNOWN_HEIGHT");
    private static final Object[] HEIGHT_KINDS = {
            Wdc.enumConstant(API + "request.WDCHeightKind", "WORLD_SURFACE"), Wdc.enumConstant(API + "request.WDCHeightKind", "OCEAN_FLOOR"),
            Wdc.enumConstant(API + "request.WDCHeightKind", "MOTION_BLOCKING"), Wdc.enumConstant(API + "request.WDCHeightKind", "MOTION_BLOCKING_NO_LEAVES")};

    // WDC.light().skyLightAt / blockLightAt: reads the light layer of the section directly. Replaces: level.getBrightness(LightLayer, pos).
    private static final MethodHandle H_SKY_LIGHT = Wdc.method("light", "skyLightAt", 4);
    private static final MethodHandle H_BLOCK_LIGHT = Wdc.method("light", "blockLightAt", 4);

    // WDC.raycast: a voxel walk that stops on the blocks you pass as a matcher and never runs another mod's shape code.
    // Replaces: level.clip(new ClipContext(...)) for line-of-sight style checks.
    private static final MethodHandle H_RAYCAST = Wdc.method("", "raycast", 10);
    private static final MethodHandle H_RAY_NEW = Wdc.ctor(API + "spatial.RaycastResult");
    private static final MethodHandle H_RAY_X = Wdc.getter(API + "spatial.RaycastResult", "x");
    private static final MethodHandle H_RAY_Y = Wdc.getter(API + "spatial.RaycastResult", "y");
    private static final MethodHandle H_RAY_Z = Wdc.getter(API + "spatial.RaycastResult", "z");
    private static final MethodHandle H_RAY_FACE = Wdc.getter(API + "spatial.RaycastResult", "face");
    private static final MethodHandle H_RAY_DIST = Wdc.getter(API + "spatial.RaycastResult", "distance");
    private static final MethodHandle H_RAY_HX = Wdc.getter(API + "spatial.RaycastResult", "hitX");
    private static final MethodHandle H_RAY_HY = Wdc.getter(API + "spatial.RaycastResult", "hitY");
    private static final MethodHandle H_RAY_HZ = Wdc.getter(API + "spatial.RaycastResult", "hitZ");

    // WDC.environment().isIndoors / solarExposure: answered from the column above the block, with light opacity taken into account.
    // Replaces: level.canSeeSky(pos) and hand-written "walk up until a solid block" loops.
    private static final MethodHandle H_INDOORS = Wdc.method("environment", "isIndoors", 4);
    private static final MethodHandle H_SOLAR = Wdc.method("environment", "solarExposure", 4);

    // WDC.fluids().measurePool: flood fill over connected fluid of the same kind with a hard cap on visited cells.
    // Replaces: a hand-written breadth-first search over level.getFluidState(pos).
    private static final MethodHandle H_POOL = Wdc.method("fluids", "measurePool", 6);
    private static final MethodHandle H_POOL_NEW = Wdc.ctor(API + "spatial.PoolMetrics");
    private static final MethodHandle H_POOL_CELLS = Wdc.getter(API + "spatial.PoolMetrics", "cells");
    private static final MethodHandle H_POOL_SOURCES = Wdc.getter(API + "spatial.PoolMetrics", "sourceCells");
    private static final MethodHandle H_POOL_SURFACE = Wdc.getter(API + "spatial.PoolMetrics", "surfaceY");
    private static final MethodHandle H_POOL_CAPPED = Wdc.getter(API + "spatial.PoolMetrics", "capped");

    // WDC.physics().collectBoxColliders: collision boxes for an AABB from a per-state shape table; full cubes never ask the game.
    // Replaces: level.getBlockCollisions(entity, aabb) and BlockState.getCollisionShape per cell.
    private static final MethodHandle H_COLLIDE = Wdc.method("physics", "collectBoxColliders", 8);
    private static final MethodHandle H_COLL_NEW = Wdc.ctor(API + "physics.ColliderBuffer");
    private static final MethodHandle H_COLL_COUNT = Wdc.virtual(API + "physics.ColliderBuffer", "count", 0);
    private static final MethodHandle H_COLL_MINX = Wdc.virtual(API + "physics.ColliderBuffer", "minX", 1);
    private static final MethodHandle H_COLL_MINY = Wdc.virtual(API + "physics.ColliderBuffer", "minY", 1);
    private static final MethodHandle H_COLL_MINZ = Wdc.virtual(API + "physics.ColliderBuffer", "minZ", 1);
    private static final MethodHandle H_COLL_MAXX = Wdc.virtual(API + "physics.ColliderBuffer", "maxX", 1);
    private static final MethodHandle H_COLL_MAXY = Wdc.virtual(API + "physics.ColliderBuffer", "maxY", 1);
    private static final MethodHandle H_COLL_MAXZ = Wdc.virtual(API + "physics.ColliderBuffer", "maxZ", 1);

    // WDC.physics().sampleBuoyancy: submerged volume per fluid kind and the fluid surface height inside an AABB in one pass.
    // Replaces: Entity.updateFluidHeightAndDoPushing style loops over level.getFluidState.
    private static final MethodHandle H_BUOY = Wdc.method("physics", "sampleBuoyancy", 8);
    private static final MethodHandle H_BUOY_NEW = Wdc.ctor(API + "physics.BuoyancyResult");
    private static final MethodHandle H_BUOY_WATER = Wdc.getter(API + "physics.BuoyancyResult", "waterRatio");
    private static final MethodHandle H_BUOY_LAVA = Wdc.getter(API + "physics.BuoyancyResult", "lavaRatio");
    private static final MethodHandle H_BUOY_ALL = Wdc.getter(API + "physics.BuoyancyResult", "submergedRatio");
    private static final MethodHandle H_BUOY_HAS_WATER = Wdc.getter(API + "physics.BuoyancyResult", "hasWater");
    private static final MethodHandle H_BUOY_HAS_LAVA = Wdc.getter(API + "physics.BuoyancyResult", "hasLava");
    private static final MethodHandle H_BUOY_SURFACE = Wdc.getter(API + "physics.BuoyancyResult", "waterSurfaceY");

    // WDC.physics().traceBlastRays: the vanilla explosion ray walk over a static blast resistance table.
    // Replaces: running Explosion.explode just to learn which blocks would break, with getBlockState and getExplosionResistance per step.
    private static final MethodHandle H_BLAST = Wdc.method("physics", "traceBlastRays", 7);
    private static final MethodHandle H_BLAST_NEW = Wdc.ctor(API + "physics.BlastResult");
    private static final MethodHandle H_BLAST_RAYS = Wdc.getter(API + "physics.BlastResult", "rays");
    private static final MethodHandle H_BLAST_COUNT = Wdc.getter(API + "physics.BlastResult", "destroyedCount");
    private static final MethodHandle H_BLAST_POS = Wdc.virtual(API + "physics.BlastResult", "position", 1);
    private static final MethodHandle H_PACK_X = Wdc.statik("net.wdc.core.world.voxel.PosPack", "x", 1);
    private static final MethodHandle H_PACK_Y = Wdc.statik("net.wdc.core.world.voxel.PosPack", "y", 1);
    private static final MethodHandle H_PACK_Z = Wdc.statik("net.wdc.core.world.voxel.PosPack", "z", 1);

    // WDC.navigation().classifyNode / fillPathGrid / canStepBetween: path classes from a per-state table instead of 10 to 15 block reads per node.
    // Replaces: WalkNodeEvaluator.getPathTypeStatic and checkNeighbourBlocks. canStepBetween has no vanilla equivalent.
    private static final MethodHandle H_NAV_NODE = Wdc.method("navigation", "classifyNode", 7);
    private static final MethodHandle H_NAV_GRID = Wdc.method("navigation", "fillPathGrid", 9);
    private static final MethodHandle H_NAV_STEP = Wdc.method("navigation", "canStepBetween", 11);

    // WDC.versions().neighborVersionStamp / changedSectionMask: change counters kept per section by WDC.
    // Replaces: polling a machine's surroundings every tick. Vanilla has no equivalent.
    private static final MethodHandle H_STAMP = Wdc.method("versions", "neighborVersionStamp", 4);
    private static final MethodHandle H_MASK = Wdc.method("versions", "changedSectionMask", 8);

    // WDC.spatial().findWorkTargetsIfChanged: returns at once when no section of the box changed since your last call.
    // Replaces: scanning the work area every tick to find targets again.
    private static final MethodHandle H_WORK = Wdc.method("spatial", "findWorkTargetsIfChanged", 11);
    private static final MethodHandle H_WORK_NEW = Wdc.ctor(API + "spatial.WorkTargets");
    private static final MethodHandle H_WORK_CHANGED = Wdc.getter(API + "spatial.WorkTargets", "changed");
    private static final MethodHandle H_WORK_COUNT = Wdc.getter(API + "spatial.WorkTargets", "count");
    private static final MethodHandle H_WORK_X = Wdc.virtual(API + "spatial.WorkTargets", "x", 1);
    private static final MethodHandle H_WORK_Y = Wdc.virtual(API + "spatial.WorkTargets", "y", 1);
    private static final MethodHandle H_WORK_Z = Wdc.virtual(API + "spatial.WorkTargets", "z", 1);

    // WDC.spatial().findWorkstationsInRadius: job site blocks in loaded chunks, nearest first, straight from the chunk data.
    // Replaces: PoiManager.getInRange, which reads point of interest data and can touch .poi files.
    private static final MethodHandle H_STATIONS = Wdc.method("spatial", "findWorkstationsInRadius", 6);
    private static final MethodHandle H_STATIONS_NEW = Wdc.ctor(API + "spatial.WorkstationHits");
    private static final MethodHandle H_STATIONS_FOUND = Wdc.getter(API + "spatial.WorkstationHits", "found");
    private static final MethodHandle H_HIT_X = Wdc.virtual(API + "spatial.WorkstationHits$Hit", "x", 0);
    private static final MethodHandle H_HIT_Y = Wdc.virtual(API + "spatial.WorkstationHits$Hit", "y", 0);
    private static final MethodHandle H_HIT_Z = Wdc.virtual(API + "spatial.WorkstationHits$Hit", "z", 0);
    private static final MethodHandle H_HIT_PROFESSION = Wdc.virtual(API + "spatial.WorkstationHits$Hit", "professionId", 0);
    private static final MethodHandle H_HIT_POI = Wdc.virtual(API + "spatial.WorkstationHits$Hit", "poiTypeId", 0);

    // WDC.structures().locateAsync / biomes().locateAsync: the search runs on a worker thread from seed and noise data, loads no chunk and
    // reads no file. Replaces: /locate style calls (ChunkGenerator.findNearestMapStructure, ServerLevel.findClosestBiome3d) that block the server thread.
    private static final MethodHandle H_LOCATE_STRUCTURE = Wdc.method("structures", "locateAsync", 5);
    private static final MethodHandle H_LOCATE_BIOME = Wdc.method("biomes", "locateAsync", 6);
    private static final MethodHandle H_LOC_STATUS = Wdc.getter(API + "world.LocateResult", "status");
    private static final MethodHandle H_LOC_FOUND_ID = Wdc.getter(API + "world.LocateResult", "foundId");
    private static final MethodHandle H_LOC_X = Wdc.getter(API + "world.LocateResult", "x");
    private static final MethodHandle H_LOC_Y = Wdc.getter(API + "world.LocateResult", "y");
    private static final MethodHandle H_LOC_Z = Wdc.getter(API + "world.LocateResult", "z");
    private static final MethodHandle H_LOC_DIST = Wdc.getter(API + "world.LocateResult", "distanceBlocks");
    private static final MethodHandle H_LOC_EXACT = Wdc.getter(API + "world.LocateResult", "exact");
    private static final MethodHandle H_LOC_MESSAGE = Wdc.getter(API + "world.LocateResult", "message");

    private static final Map<Block, Object> MATCHERS = new ConcurrentHashMap<>();
    private static final ThreadLocal<Object> NEXT = ThreadLocal.withInitial(() -> Wdc.create(H_NEXT_NEW));
    private static final ThreadLocal<Object> RAY = ThreadLocal.withInitial(() -> Wdc.create(H_RAY_NEW));
    private static final ThreadLocal<Object> POOL = ThreadLocal.withInitial(() -> Wdc.create(H_POOL_NEW));
    private static final ThreadLocal<Object> COLLIDERS = ThreadLocal.withInitial(() -> Wdc.create(H_COLL_NEW));
    private static final ThreadLocal<Object> BUOYANCY = ThreadLocal.withInitial(() -> Wdc.create(H_BUOY_NEW));
    private static final ThreadLocal<Object> BLAST = ThreadLocal.withInitial(() -> Wdc.create(H_BLAST_NEW));
    private static final ThreadLocal<Object> WORK = ThreadLocal.withInitial(() -> Wdc.create(H_WORK_NEW));
    private static final ThreadLocal<Object> STATIONS = ThreadLocal.withInitial(() -> Wdc.create(H_STATIONS_NEW));

    private static final boolean AVAILABLE = Wdc.ROOT != null && H_VERSION != null;
    private static final String VERSION = readVersion();

    private static String readVersion() {
        if (!AVAILABLE) return "none";
        try {
            return (String) H_VERSION.invokeExact();
        } catch (Throwable t) {
            return "unknown";
        }
    }

    public static boolean isAvailable() {
        return AVAILABLE;
    }

    public static String backend() {
        return AVAILABLE ? "WorldData Core " + VERSION : "vanilla";
    }

    public static List<String> failedBindings() {
        return List.copyOf(Wdc.FAILED);
    }

    public static String navName(int pathClass) {
        if (pathClass == NAV_UNLOADED) return "UNLOADED";
        return pathClass >= 0 && pathClass < NAV_NAMES.length ? NAV_NAMES[pathClass] : "UNKNOWN";
    }

    private static Object matcherOf(Block block) {
        return MATCHERS.computeIfAbsent(block, b -> {
            try {
                return (Object) H_MATCH_BLOCK.invokeExact(BuiltInRegistries.BLOCK.getKey(b).toString());
            } catch (Throwable t) {
                throw new IllegalStateException(t);
            }
        });
    }

    // ------------------------------------------------------------------------------------------
    // Blocks
    // ------------------------------------------------------------------------------------------

    public static BlockPos findFirstBlock(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, Block block) {
        if (H_FIND_NEXT != null && H_NEXT_NEW != null && H_NEXT_FOUND != null && H_MATCH_BLOCK != null) {
            try {
                Object out = NEXT.get();
                Object result = (Object) H_FIND_NEXT.invokeExact(level, minX, minY, minZ, maxX, maxY, maxZ, matcherOf(block), 0L, out);
                if (!(boolean) H_NEXT_FOUND.invokeExact(result)) return null;
                return new BlockPos((int) H_NEXT_X.invokeExact(result), (int) H_NEXT_Y.invokeExact(result), (int) H_NEXT_Z.invokeExact(result));
            } catch (Throwable t) {
                noteFailure("findFirstBlock", t);
            }
        }
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = Math.max(minY, level.getMinBuildHeight()); y <= Math.min(maxY, level.getMaxBuildHeight() - 1); y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    cursor.set(x, y, z);
                    if (level.hasChunkAt(cursor) && level.getBlockState(cursor).is(block)) return cursor.immutable();
                }
            }
        }
        return null;
    }

    public static int blockEntityCountInChunk(Level level, int chunkX, int chunkZ) {
        if (H_BE_CHUNK != null) {
            try {
                return (int) H_BE_CHUNK.invokeExact(level, chunkX, chunkZ);
            } catch (Throwable t) {
                noteFailure("blockEntityCountInChunk", t);
            }
        }
        LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
        return chunk == null ? 0 : chunk.getBlockEntities().size();
    }

    public static int blockEntityCountByType(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, BlockEntityType<?> type) {
        ResourceLocation key = BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type);
        if (key == null) return 0;
        if (H_BE_TYPE != null) {
            try {
                return (int) H_BE_TYPE.invokeExact(level, minX, minY, minZ, maxX, maxY, maxZ, key.toString());
            } catch (Throwable t) {
                noteFailure("blockEntityCountByType", t);
            }
        }
        int total = 0;
        for (int cz = minZ >> 4; cz <= maxZ >> 4; cz++) {
            for (int cx = minX >> 4; cx <= maxX >> 4; cx++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                for (Map.Entry<BlockPos, BlockEntity> entry : chunk.getBlockEntities().entrySet()) {
                    BlockPos p = entry.getKey();
                    if (p.getX() >= minX && p.getX() <= maxX && p.getY() >= minY && p.getY() <= maxY && p.getZ() >= minZ && p.getZ() <= maxZ
                            && entry.getValue().getType() == type) total++;
                }
            }
        }
        return total;
    }

    // ------------------------------------------------------------------------------------------
    // Heights and light
    // ------------------------------------------------------------------------------------------

    public static int topY(Level level, int x, int z, HeightType kind) {
        if (H_NEIGHBORHOOD != null && H_TOP_Y != null && UNKNOWN_HEIGHT instanceof Integer unknown && HEIGHT_KINDS[kind.ordinal()] != null) {
            try {
                Object neighborhood = (Object) H_NEIGHBORHOOD.invokeExact(level, x >> 4, z >> 4);
                int y = (int) H_TOP_Y.invokeExact(neighborhood, x, z, HEIGHT_KINDS[kind.ordinal()]);
                return y == unknown ? NO_HEIGHT : y;
            } catch (Throwable t) {
                noteFailure("topY", t);
            }
        }
        if (!level.hasChunk(x >> 4, z >> 4)) return NO_HEIGHT;
        return level.getHeight(kind.vanilla, x, z) - 1;
    }

    public static int skyLight(Level level, BlockPos pos) {
        if (H_SKY_LIGHT != null) {
            try {
                return (int) H_SKY_LIGHT.invokeExact(level, pos.getX(), pos.getY(), pos.getZ());
            } catch (Throwable t) {
                noteFailure("skyLight", t);
            }
        }
        return level.getBrightness(LightLayer.SKY, pos);
    }

    public static int blockLight(Level level, BlockPos pos) {
        if (H_BLOCK_LIGHT != null) {
            try {
                return (int) H_BLOCK_LIGHT.invokeExact(level, pos.getX(), pos.getY(), pos.getZ());
            } catch (Throwable t) {
                noteFailure("blockLight", t);
            }
        }
        return level.getBrightness(LightLayer.BLOCK, pos);
    }

    // ------------------------------------------------------------------------------------------
    // Raycast and environment
    // ------------------------------------------------------------------------------------------

    public static RayHit raycast(Level level, Vec3 from, Vec3 direction, double maxDistance) {
        if (H_RAYCAST != null && H_RAY_NEW != null && H_MATCH_SOLID != null && H_RAY_X != null && H_RAY_FACE != null) {
            try {
                Object out = RAY.get();
                Object solid = (Object) H_MATCH_SOLID.invokeExact();
                boolean hit = (boolean) H_RAYCAST.invokeExact(level, from.x, from.y, from.z, direction.x, direction.y, direction.z, maxDistance, solid, out);
                if (!hit) return null;
                int face = (int) H_RAY_FACE.invokeExact(out);
                Direction direction6 = face < 0 || face > 5 ? null : new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP, Direction.DOWN}[face];
                return new RayHit(new BlockPos((int) H_RAY_X.invokeExact(out), (int) H_RAY_Y.invokeExact(out), (int) H_RAY_Z.invokeExact(out)), direction6,
                        new Vec3((double) H_RAY_HX.invokeExact(out), (double) H_RAY_HY.invokeExact(out), (double) H_RAY_HZ.invokeExact(out)),
                        (double) H_RAY_DIST.invokeExact(out));
            } catch (Throwable t) {
                noteFailure("raycast", t);
            }
        }
        Vec3 to = from.add(direction.normalize().scale(maxDistance));
        BlockHitResult result = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        if (result.getType() == HitResult.Type.MISS) return null;
        return new RayHit(result.getBlockPos(), result.getDirection(), result.getLocation(), result.getLocation().distanceTo(from));
    }

    public static boolean isIndoors(Level level, BlockPos pos) {
        if (H_INDOORS != null) {
            try {
                return (boolean) H_INDOORS.invokeExact(level, pos.getX(), pos.getY(), pos.getZ());
            } catch (Throwable t) {
                noteFailure("isIndoors", t);
            }
        }
        return !level.canSeeSky(pos.above());
    }

    public static double solarExposure(Level level, BlockPos pos) {
        if (H_SOLAR != null) {
            try {
                return (double) H_SOLAR.invokeExact(level, pos.getX(), pos.getY(), pos.getZ());
            } catch (Throwable t) {
                noteFailure("solarExposure", t);
            }
        }
        return level.canSeeSky(pos.above()) ? 1.0 : 0.0;
    }

    public static PoolInfo measurePool(Level level, BlockPos start, int maxCells) {
        if (H_POOL != null && H_POOL_NEW != null && H_POOL_CELLS != null) {
            try {
                Object out = POOL.get();
                Object result = (Object) H_POOL.invokeExact(level, start.getX(), start.getY(), start.getZ(), maxCells, out);
                return new PoolInfo((int) H_POOL_CELLS.invokeExact(result), (int) H_POOL_SOURCES.invokeExact(result),
                        (double) H_POOL_SURFACE.invokeExact(result), (boolean) H_POOL_CAPPED.invokeExact(result));
            } catch (Throwable t) {
                noteFailure("measurePool", t);
            }
        }
        FluidState first = level.getFluidState(start);
        if (first.isEmpty()) return new PoolInfo(0, 0, Double.NaN, false);
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        int cells = 0;
        int sources = 0;
        double surface = Double.NaN;
        boolean capped = false;
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            if (cells >= maxCells) {
                capped = true;
                break;
            }
            FluidState state = level.getFluidState(pos);
            cells++;
            if (state.isSource()) sources++;
            double top = pos.getY() + state.getHeight(level, pos);
            if (Double.isNaN(surface) || top > surface) surface = top;
            for (Direction d : Direction.values()) {
                BlockPos next = pos.relative(d);
                if (seen.contains(next) || !level.hasChunkAt(next)) continue;
                if (level.getFluidState(next).getType().isSame(first.getType())) {
                    seen.add(next);
                    queue.add(next);
                }
            }
        }
        return new PoolInfo(cells, sources, surface, capped);
    }

    // ------------------------------------------------------------------------------------------
    // Physics
    // ------------------------------------------------------------------------------------------

    public static Colliders collectColliders(Level level, AABB box) {
        Colliders out = new Colliders();
        if (H_COLLIDE != null && H_COLL_NEW != null && H_COLL_COUNT != null && H_COLL_MINX != null && H_COLL_MAXZ != null) {
            try {
                Object buffer = COLLIDERS.get();
                H_COLLIDE.invokeExact(level, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, buffer);
                int n = (int) H_COLL_COUNT.invokeExact(buffer);
                for (int i = 0; i < n; i++) {
                    out.add((double) H_COLL_MINX.invokeExact(buffer, i), (double) H_COLL_MINY.invokeExact(buffer, i), (double) H_COLL_MINZ.invokeExact(buffer, i),
                            (double) H_COLL_MAXX.invokeExact(buffer, i), (double) H_COLL_MAXY.invokeExact(buffer, i), (double) H_COLL_MAXZ.invokeExact(buffer, i));
                }
                return out;
            } catch (Throwable t) {
                noteFailure("collectColliders", t);
                out = new Colliders();
            }
        }
        for (VoxelShape shape : level.getBlockCollisions(null, box)) {
            Colliders target = out;
            shape.forAllBoxes((x1, y1, z1, x2, y2, z2) -> {
                if (x1 < box.maxX && x2 > box.minX && y1 < box.maxY && y2 > box.minY && z1 < box.maxZ && z2 > box.minZ) target.add(x1, y1, z1, x2, y2, z2);
            });
        }
        return out;
    }

    public static Buoyancy sampleBuoyancy(Level level, AABB box) {
        if (H_BUOY != null && H_BUOY_NEW != null && H_BUOY_WATER != null && H_BUOY_SURFACE != null) {
            try {
                Object out = BUOYANCY.get();
                H_BUOY.invokeExact(level, box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ, out);
                return new Buoyancy((double) H_BUOY_WATER.invokeExact(out), (double) H_BUOY_LAVA.invokeExact(out), (double) H_BUOY_ALL.invokeExact(out),
                        (boolean) H_BUOY_HAS_WATER.invokeExact(out), (boolean) H_BUOY_HAS_LAVA.invokeExact(out), (double) H_BUOY_SURFACE.invokeExact(out));
            } catch (Throwable t) {
                noteFailure("sampleBuoyancy", t);
            }
        }
        double volume = (box.maxX - box.minX) * (box.maxY - box.minY) * (box.maxZ - box.minZ);
        double water = 0.0;
        double lava = 0.0;
        double surface = Double.NaN;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = (int) Math.floor(box.minY); y < Math.ceil(box.maxY); y++) {
            for (int z = (int) Math.floor(box.minZ); z < Math.ceil(box.maxZ); z++) {
                for (int x = (int) Math.floor(box.minX); x < Math.ceil(box.maxX); x++) {
                    cursor.set(x, y, z);
                    if (!level.hasChunkAt(cursor)) continue;
                    FluidState fluid = level.getFluidState(cursor);
                    if (fluid.isEmpty()) continue;
                    double top = y + fluid.getHeight(level, cursor);
                    double dx = Math.min(box.maxX, x + 1.0) - Math.max(box.minX, x);
                    double dz = Math.min(box.maxZ, z + 1.0) - Math.max(box.minZ, z);
                    double dy = Math.min(box.maxY, top) - Math.max(box.minY, y);
                    if (dx <= 0.0 || dz <= 0.0 || dy <= 0.0) continue;
                    if (fluid.is(FluidTags.WATER)) {
                        water += dx * dz * dy;
                        if (Double.isNaN(surface) || top > surface) surface = top;
                    } else if (fluid.is(FluidTags.LAVA)) lava += dx * dz * dy;
                }
            }
        }
        return new Buoyancy(Math.min(1.0, water / volume), Math.min(1.0, lava / volume), Math.min(1.0, (water + lava) / volume), water > 0.0, lava > 0.0, surface);
    }

    public static Blast traceBlast(Level level, double x, double y, double z, double radius, double power) {
        if (H_BLAST != null && H_BLAST_NEW != null && H_BLAST_COUNT != null && H_BLAST_POS != null && H_PACK_X != null) {
            try {
                Object out = BLAST.get();
                H_BLAST.invokeExact(level, x, y, z, radius, power, out);
                int n = (int) H_BLAST_COUNT.invokeExact(out);
                List<BlockPos> list = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    long packed = (long) H_BLAST_POS.invokeExact(out, i);
                    list.add(new BlockPos((int) H_PACK_X.invokeExact(packed), (int) H_PACK_Y.invokeExact(packed), (int) H_PACK_Z.invokeExact(packed)));
                }
                return new Blast((int) H_BLAST_RAYS.invokeExact(out), list);
            } catch (Throwable t) {
                noteFailure("traceBlast", t);
            }
        }
        Set<BlockPos> destroyed = new java.util.LinkedHashSet<>();
        int rays = 0;
        for (int j = 0; j < 16; j++) {
            for (int k = 0; k < 16; k++) {
                for (int l = 0; l < 16; l++) {
                    if (j != 0 && j != 15 && k != 0 && k != 15 && l != 0 && l != 15) continue;
                    double dx = j / 15.0F * 2.0F - 1.0F;
                    double dy = k / 15.0F * 2.0F - 1.0F;
                    double dz = l / 15.0F * 2.0F - 1.0F;
                    double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    dx /= len;
                    dy /= len;
                    dz /= len;
                    rays++;
                    float strength = (float) power;
                    double cx = x;
                    double cy = y;
                    double cz = z;
                    for (; strength > 0.0F; strength -= 0.22500001F) {
                        double ex = cx - x;
                        double ey = cy - y;
                        double ez = cz - z;
                        if (ex * ex + ey * ey + ez * ez > radius * radius) break;
                        BlockPos pos = BlockPos.containing(cx, cy, cz);
                        if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos)) break;
                        BlockState state = level.getBlockState(pos);
                        FluidState fluid = state.getFluidState();
                        if (!(state.isAir() && fluid.isEmpty())) {
                            float resistance = Math.max(state.getBlock().getExplosionResistance(), fluid.getExplosionResistance());
                            strength -= (resistance + 0.3F) * 0.3F;
                            if (strength > 0.0F) destroyed.add(pos.immutable());
                        }
                        cx += dx * 0.30000001192092896;
                        cy += dy * 0.30000001192092896;
                        cz += dz * 0.30000001192092896;
                    }
                }
            }
        }
        return new Blast(rays, new ArrayList<>(destroyed));
    }

    // ------------------------------------------------------------------------------------------
    // Navigation
    // ------------------------------------------------------------------------------------------

    public static int classifyNode(Level level, BlockPos pos, double mobHeight, double mobWidth, int flags) {
        if (H_NAV_NODE != null) {
            try {
                return (int) H_NAV_NODE.invokeExact(level, pos.getX(), pos.getY(), pos.getZ(), mobHeight, mobWidth, flags);
            } catch (Throwable t) {
                noteFailure("classifyNode", t);
            }
        }
        return vanillaNode(level, pos.getX(), pos.getY(), pos.getZ(), mobHeight, mobWidth, flags);
    }

    public static byte[] fillPathGrid(Level level, int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ, int flags) {
        byte[] out = new byte[sizeX * sizeY * sizeZ];
        if (H_NAV_GRID != null) {
            try {
                H_NAV_GRID.invokeExact(level, minX, minY, minZ, sizeX, sizeY, sizeZ, flags, out);
                return out;
            } catch (Throwable t) {
                noteFailure("fillPathGrid", t);
            }
        }
        for (int y = 0; y < sizeY; y++) {
            for (int z = 0; z < sizeZ; z++) {
                for (int x = 0; x < sizeX; x++) {
                    int cls = vanillaStatic(level, minX + x, minY + y, minZ + z);
                    out[(y * sizeZ + z) * sizeX + x] = (byte) applyDoors(cls, flags);
                }
            }
        }
        return out;
    }

    public static int canStepBetween(Level level, BlockPos from, BlockPos to, double maxStepUp, double maxDrop, double mobHeight, int flags) {
        if (H_NAV_STEP != null) {
            try {
                return (int) H_NAV_STEP.invokeExact(level, from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ(), maxStepUp, maxDrop, mobHeight, flags);
            } catch (Throwable t) {
                noteFailure("canStepBetween", t);
            }
        }
        return STEP_UNSUPPORTED;
    }

    private static int vanillaBase(Level level, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        if (!level.hasChunkAt(pos) || y < level.getMinBuildHeight() || y >= level.getMaxBuildHeight()) return NAV_UNLOADED;
        PathType type = PathProbe.read(level, pos);
        String name = type == null ? "BLOCKED" : type.name();
        for (int i = 0; i < NAV_NAMES.length; i++) if (NAV_NAMES[i].equals(name)) return i;
        return NAV_NAMES.length - 1;
    }

    // WalkNodeEvaluator.getPathTypeFromState is protected in 1.21.1, so it is reached through this subclass.
    private static final class PathProbe extends WalkNodeEvaluator {
        static PathType read(Level level, BlockPos pos) {
            return getPathTypeFromState(level, pos);
        }
    }

    private static int vanillaStatic(Level level, int x, int y, int z) {
        int base = vanillaBase(level, x, y, z);
        if (base == NAV_UNLOADED) return base;
        int type = base;
        if (type == NAV_OPEN && y >= level.getMinBuildHeight() + 1) {
            int below = vanillaBase(level, x, y - 1, z);
            if (below == NAV_UNLOADED) return NAV_UNLOADED;
            type = below != NAV_WALKABLE && below != NAV_OPEN && below != NAV_WATER && below != NAV_LAVA ? NAV_WALKABLE : NAV_OPEN;
            if (below == 15) type = 15;
            if (below == 17) type = 17;
            if (below == 23) type = 23;
            if (below == 6) type = 7;
            if (below == 25) type = 25;
        }
        if (type == NAV_WALKABLE) {
            for (int i = -1; i <= 1; i++) {
                for (int j = -1; j <= 1; j++) {
                    for (int k = -1; k <= 1; k++) {
                        if (i == 0 && k == 0) continue;
                        int n = vanillaBase(level, x + i, y + j, z + k);
                        if (n == 17) return 16;
                        if (n == 15 || n == NAV_LAVA) return 14;
                        if (n == NAV_WATER) return 11;
                        if (n == 25) return 25;
                    }
                }
            }
        }
        return type;
    }

    private static int applyDoors(int cls, int flags) {
        if (cls == 19 && (flags & NAV_FLAG_OPEN_DOORS) != 0 && (flags & NAV_FLAG_PASS_DOORS) != 0) return NAV_WALKABLE_DOOR;
        if (cls == 18 && (flags & NAV_FLAG_PASS_DOORS) == 0) return NAV_BLOCKED;
        return cls;
    }

    private static int vanillaNode(Level level, int x, int y, int z, double mobHeight, double mobWidth, int flags) {
        int w = (int) Math.floor(mobWidth + 1.0F);
        int h = (int) Math.floor(mobHeight + 1.0F);
        long mask = 0L;
        for (int dx = 0; dx < w; dx++) {
            for (int dy = 0; dy < h; dy++) {
                for (int dz = 0; dz < w; dz++) {
                    int cls = vanillaStatic(level, x + dx, y + dy, z + dz);
                    if (cls == NAV_UNLOADED) return NAV_UNLOADED;
                    mask |= 1L << applyDoors(cls, flags);
                }
            }
        }
        if ((mask & (1L << NAV_FENCE)) != 0L) return NAV_FENCE;
        if ((mask & (1L << 13)) != 0L) return 13;
        int best = NAV_BLOCKED;
        for (int cls = 0; cls < NAV_NAMES.length; cls++) {
            if ((mask & (1L << cls)) == 0L) continue;
            float malus = defaultMalus(cls);
            if (malus < 0.0F) return cls;
            if (malus >= defaultMalus(best)) best = cls;
        }
        return best;
    }

    private static float defaultMalus(int cls) {
        String name = navName(cls);
        try {
            return PathType.valueOf(name).getMalus();
        } catch (IllegalArgumentException unknown) {
            return 0.0F;
        }
    }

    // ------------------------------------------------------------------------------------------
    // Idle-machine gates
    // ------------------------------------------------------------------------------------------

    public static long neighborVersionStamp(Level level, BlockPos pos) {
        if (H_STAMP != null) {
            try {
                return (long) H_STAMP.invokeExact(level, pos.getX(), pos.getY(), pos.getZ());
            } catch (Throwable t) {
                noteFailure("neighborVersionStamp", t);
            }
        }
        return System.nanoTime();
    }

    public static long changedSectionMask(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, long[] lastVersions) {
        if (H_MASK != null) {
            try {
                return (long) H_MASK.invokeExact(level, minX, minY, minZ, maxX, maxY, maxZ, lastVersions);
            } catch (Throwable t) {
                noteFailure("changedSectionMask", t);
            }
        }
        return -1L;
    }

    public static WorkTargets findWorkTargetsIfChanged(Level level, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, Block target, long[] lastVersions, int maxResults) {
        if (H_WORK != null && H_WORK_NEW != null && H_WORK_CHANGED != null && H_MATCH_BLOCK != null) {
            try {
                Object out = WORK.get();
                Object result = (Object) H_WORK.invokeExact(level, minX, minY, minZ, maxX, maxY, maxZ, matcherOf(target), lastVersions, maxResults, out);
                if (!(boolean) H_WORK_CHANGED.invokeExact(result)) return new WorkTargets(false, List.of());
                int n = (int) H_WORK_COUNT.invokeExact(result);
                List<BlockPos> list = new ArrayList<>(n);
                for (int i = 0; i < n; i++) list.add(new BlockPos((int) H_WORK_X.invokeExact(result, i), (int) H_WORK_Y.invokeExact(result, i), (int) H_WORK_Z.invokeExact(result, i)));
                return new WorkTargets(true, list);
            } catch (Throwable t) {
                noteFailure("findWorkTargetsIfChanged", t);
            }
        }
        List<BlockPos> list = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = minY; y <= maxY && list.size() < maxResults; y++) {
            for (int z = minZ; z <= maxZ && list.size() < maxResults; z++) {
                for (int x = minX; x <= maxX && list.size() < maxResults; x++) {
                    cursor.set(x, y, z);
                    if (level.hasChunkAt(cursor) && level.getBlockState(cursor).is(target)) list.add(cursor.immutable());
                }
            }
        }
        return new WorkTargets(true, list);
    }

    public static List<Workstation> findWorkstations(Level level, BlockPos center, int radius) {
        if (H_STATIONS != null && H_STATIONS_NEW != null && H_STATIONS_FOUND != null && H_HIT_X != null) {
            try {
                Object out = STATIONS.get();
                Object result = (Object) H_STATIONS.invokeExact(level, center.getX(), center.getY(), center.getZ(), radius, out);
                List<?> hits = (List<?>) H_STATIONS_FOUND.invokeExact(result);
                List<Workstation> list = new ArrayList<>(hits.size());
                for (Object hit : hits) {
                    list.add(new Workstation(new BlockPos((int) H_HIT_X.invokeExact(hit), (int) H_HIT_Y.invokeExact(hit), (int) H_HIT_Z.invokeExact(hit)),
                            (String) H_HIT_PROFESSION.invokeExact(hit), (String) H_HIT_POI.invokeExact(hit)));
                }
                return list;
            } catch (Throwable t) {
                noteFailure("findWorkstations", t);
            }
        }
        if (!(level instanceof ServerLevel server)) return List.of();
        Predicate<Holder<net.minecraft.world.entity.ai.village.poi.PoiType>> anyJob = VillagerProfession.ALL_ACQUIRABLE_JOBS;
        List<Workstation> list = new ArrayList<>();
        server.getPoiManager().getInRange(anyJob, center, radius, PoiManager.Occupancy.ANY).forEach((PoiRecord record) -> {
            String profession = "";
            for (VillagerProfession candidate : BuiltInRegistries.VILLAGER_PROFESSION) {
                ResourceLocation key = BuiltInRegistries.VILLAGER_PROFESSION.getKey(candidate);
                if (key != null && !key.getPath().equals("none") && candidate.acquirableJobSite().test(record.getPoiType())) {
                    profession = key.toString();
                    break;
                }
            }
            String poi = record.getPoiType().unwrapKey().map(k -> k.location().toString()).orElse("");
            list.add(new Workstation(record.getPos(), profession, poi));
        });
        list.sort(java.util.Comparator.comparingDouble(w -> w.pos().distSqr(center)));
        return list;
    }

    // ------------------------------------------------------------------------------------------
    // Locators
    // ------------------------------------------------------------------------------------------

    public static CompletableFuture<Located> locateStructureAsync(Level level, String structureIdOrTag, int x, int z, int radiusChunks) {
        if (H_LOCATE_STRUCTURE != null && H_LOC_STATUS != null) {
            try {
                CompletableFuture<?> future = (CompletableFuture<?>) H_LOCATE_STRUCTURE.invokeExact(level, structureIdOrTag, x, z, radiusChunks);
                return future.thenApply(WorldDataFacade::convertLocate);
            } catch (Throwable t) {
                noteFailure("locateStructureAsync", t);
            }
        }
        if (!(level instanceof ServerLevel server)) return CompletableFuture.completedFuture(Located.of(LocateStatus.UNAVAILABLE, "structures are server data"));
        Registry<Structure> registry = server.registryAccess().registryOrThrow(Registries.STRUCTURE);
        HolderSet<Structure> set;
        if (structureIdOrTag.startsWith("#")) {
            ResourceLocation tag = ResourceLocation.tryParse(structureIdOrTag.substring(1));
            set = tag == null ? null : registry.getTag(TagKey.create(Registries.STRUCTURE, tag)).orElse(null);
        } else {
            ResourceLocation id = ResourceLocation.tryParse(structureIdOrTag);
            set = id == null ? null : registry.getHolder(ResourceKey.create(Registries.STRUCTURE, id)).map(h -> (HolderSet<Structure>) HolderSet.direct(h)).orElse(null);
        }
        if (set == null) return CompletableFuture.completedFuture(Located.of(LocateStatus.UNKNOWN_TARGET, "no structure matches " + structureIdOrTag));
        Pair<BlockPos, Holder<Structure>> found = server.getChunkSource().getGenerator().findNearestMapStructure(server, set, new BlockPos(x, 64, z), radiusChunks, false);
        if (found == null) return CompletableFuture.completedFuture(Located.of(LocateStatus.NOT_FOUND, "nothing found"));
        ResourceLocation key = registry.getKey(found.getSecond().value());
        BlockPos at = found.getFirst();
        return CompletableFuture.completedFuture(new Located(LocateStatus.FOUND, key == null ? null : key.toString(), at, Math.sqrt(at.distSqr(new BlockPos(x, at.getY(), z))), true, "vanilla search"));
    }

    public static CompletableFuture<Located> locateBiomeAsync(Level level, String biomeIdOrTag, int x, int y, int z, int radiusBlocks) {
        if (H_LOCATE_BIOME != null && H_LOC_STATUS != null) {
            try {
                CompletableFuture<?> future = (CompletableFuture<?>) H_LOCATE_BIOME.invokeExact(level, biomeIdOrTag, x, y, z, radiusBlocks);
                return future.thenApply(WorldDataFacade::convertLocate);
            } catch (Throwable t) {
                noteFailure("locateBiomeAsync", t);
            }
        }
        if (!(level instanceof ServerLevel server)) return CompletableFuture.completedFuture(Located.of(LocateStatus.UNAVAILABLE, "biome generation is server data"));
        Registry<Biome> registry = server.registryAccess().registryOrThrow(Registries.BIOME);
        Predicate<Holder<Biome>> test;
        if (biomeIdOrTag.startsWith("#")) {
            ResourceLocation tag = ResourceLocation.tryParse(biomeIdOrTag.substring(1));
            if (tag == null) return CompletableFuture.completedFuture(Located.of(LocateStatus.UNKNOWN_TARGET, "bad tag"));
            TagKey<Biome> key = TagKey.create(Registries.BIOME, tag);
            test = holder -> holder.is(key);
        } else {
            ResourceLocation id = ResourceLocation.tryParse(biomeIdOrTag);
            if (id == null || registry.getOptional(id).isEmpty()) return CompletableFuture.completedFuture(Located.of(LocateStatus.UNKNOWN_TARGET, "no biome matches " + biomeIdOrTag));
            ResourceKey<Biome> key = ResourceKey.create(Registries.BIOME, id);
            test = holder -> holder.is(key);
        }
        Pair<BlockPos, Holder<Biome>> found = server.findClosestBiome3d(test, new BlockPos(x, y, z), radiusBlocks, 32, 64);
        if (found == null) return CompletableFuture.completedFuture(Located.of(LocateStatus.NOT_FOUND, "nothing found"));
        ResourceLocation key = registry.getKey(found.getSecond().value());
        BlockPos at = found.getFirst();
        return CompletableFuture.completedFuture(new Located(LocateStatus.FOUND, key == null ? null : key.toString(), at, Math.sqrt(at.distSqr(new BlockPos(x, y, z))), true, "vanilla search"));
    }

    private static Located convertLocate(Object result) {
        try {
            String status = ((Enum<?>) (Object) H_LOC_STATUS.invokeExact(result)).name();
            LocateStatus mapped = switch (status) {
                case "FOUND" -> LocateStatus.FOUND;
                case "NOT_FOUND" -> LocateStatus.NOT_FOUND;
                case "CANCELLED" -> LocateStatus.CANCELLED;
                case "UNKNOWN_TARGET" -> LocateStatus.UNKNOWN_TARGET;
                case "UNAVAILABLE_ON_CLIENT" -> LocateStatus.UNAVAILABLE;
                default -> LocateStatus.FAILED;
            };
            String message = (String) H_LOC_MESSAGE.invokeExact(result);
            if (mapped != LocateStatus.FOUND) return Located.of(mapped, message);
            BlockPos pos = new BlockPos((int) H_LOC_X.invokeExact(result), (int) H_LOC_Y.invokeExact(result), (int) H_LOC_Z.invokeExact(result));
            return new Located(mapped, (String) H_LOC_FOUND_ID.invokeExact(result), pos, (double) H_LOC_DIST.invokeExact(result), (boolean) H_LOC_EXACT.invokeExact(result), message);
        } catch (Throwable t) {
            return Located.of(LocateStatus.FAILED, t.toString());
        }
    }

    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();

    private static void noteFailure(String operation, Throwable cause) {
        if (REPORTED.add(operation)) {
            System.err.println("[WorldDataFacade] " + operation + " fell back to vanilla: " + cause);
        }
    }
}

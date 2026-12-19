package com.example.yourmod.worlddata;

// ============================================================================================
// VersionCheckExample - shows how to check which backend WorldDataFacade is using.
//
// Copy it next to WorldDataFacade (same relocated package) or just read it. Call logBackend
// once from your mod's setup code, and selfTest from a command or a test world if you want to
// see every bound WDC call answer.
// ============================================================================================

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import java.util.function.Consumer;

public final class VersionCheckExample {

    private VersionCheckExample() {}

    // Prints which backend is active. "WorldData Core 2.0" means the fast calls are bound;
    // "vanilla" means WorldData Core is not installed and every facade method runs plain Minecraft code.
    public static void logBackend(Consumer<String> log) {
        log.accept("World data backend: " + WorldDataFacade.backend());
        if (WorldDataFacade.isAvailable() && !WorldDataFacade.failedBindings().isEmpty()) {
            // A binding fails when this WDC version does not have a method this facade expects.
            // Those calls fall back to vanilla on their own; the list tells you which ones.
            log.accept("Calls using the vanilla fallback: " + WorldDataFacade.failedBindings());
        }
    }

    // Runs one call from each group around a position and logs the answers. Run it on the thread that owns the level.
    public static void selfTest(Level level, BlockPos pos, Consumer<String> log) {
        // WDC light().skyLightAt / blockLightAt - replaces level.getBrightness(LightLayer, pos).
        log.accept("sky light " + WorldDataFacade.skyLight(level, pos) + ", block light " + WorldDataFacade.blockLight(level, pos));

        // WDC neighborhood(...).topY - replaces level.getHeight(Heightmap.Types, x, z) - 1 without loading chunks.
        log.accept("surface Y " + WorldDataFacade.topY(level, pos.getX(), pos.getZ(), WorldDataFacade.HeightType.WORLD_SURFACE));

        // WDC environment().isIndoors / solarExposure - replaces level.canSeeSky(pos).
        log.accept("indoors " + WorldDataFacade.isIndoors(level, pos) + ", solar exposure " + WorldDataFacade.solarExposure(level, pos));

        // WDC physics().collectBoxColliders - replaces level.getBlockCollisions(entity, aabb).
        AABB box = new AABB(pos).inflate(1.0);
        log.accept("collision boxes around the position " + WorldDataFacade.collectColliders(level, box).count);

        // WDC fluids().measurePool - replaces a hand-written flood fill over fluid states.
        WorldDataFacade.PoolInfo pool = WorldDataFacade.measurePool(level, pos, 4096);
        log.accept("connected fluid cells " + pool.cells());

        // WDC navigation().classifyNode - replaces WalkNodeEvaluator.getPathTypeStatic for a node.
        log.accept("path class " + WorldDataFacade.navName(WorldDataFacade.classifyNode(level, pos, 1.8, 0.6, 0)));

        // WDC versions().neighborVersionStamp - no vanilla equivalent; without WDC it returns a fresh value every call
        // so a machine that compares stamps simply rescans every time.
        log.accept("neighbourhood stamp " + WorldDataFacade.neighborVersionStamp(level, pos));
    }
}

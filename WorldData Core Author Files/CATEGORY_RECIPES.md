# Category recipes

Each recipe shows the Minecraft way, the facade way, and what to keep in mind. Every call below works without WorldData Core installed (see `README_FIRST.md`). All of them belong on the thread that owns the level.

## Machines and automation (idle machines)

A machine should do nothing while nothing around it changed.

```java
private final long[] seen = new long[8];

void tick(Level level, BlockPos pos) {
    long dirty = WorldDataFacade.changedSectionMask(level, minX, minY, minZ, maxX, maxY, maxZ, seen);
    if (dirty == 0L) return;
    var work = WorldDataFacade.findWorkTargetsIfChanged(level, minX, minY, minZ, maxX, maxY, maxZ, Blocks.WHEAT, seen, 256);
    for (BlockPos target : work.positions()) { /* handle target */ }
}
```

- Minecraft way: scan the work area with `getBlockState` every few ticks.
- `changedSectionMask` has at most 64 sections per box; it updates `seen` for you. A new array counts as "everything changed".
- Without WorldData Core the mask is always `-1L`, so the machine scans every time, exactly like the old code.

## Quarries, builders and block finders

```java
BlockPos ore = WorldDataFacade.findFirstBlock(level, minX, minY, minZ, maxX, maxY, maxZ, Blocks.DIAMOND_ORE);
```

- Minecraft way: three nested loops with `level.getBlockState(pos).is(block)`.
- The scan only reads loaded chunks and returns `null` when nothing matches.

## Mobs and pathfinding

```java
int type = WorldDataFacade.classifyNode(level, pos, mob.getBbHeight(), mob.getBbWidth(),
        WorldDataFacade.NAV_FLAG_OPEN_DOORS | WorldDataFacade.NAV_FLAG_PASS_DOORS);
byte[] grid = WorldDataFacade.fillPathGrid(level, minX, minY, minZ, sizeX, sizeY, sizeZ, 0);
int step = WorldDataFacade.canStepBetween(level, from, to, 1.0, 3.0, mob.getBbHeight(), 0);
```

- Minecraft way: `WalkNodeEvaluator.getPathTypeStatic` for every node.
- The numbers are path classes (`navName(type)` gives the vanilla `PathType` name). Apply your own maluses to them.
- `canStepBetween` has no Minecraft version; without WorldData Core it returns `STEP_UNSUPPORTED` and you keep your own check.
- `fillPathGrid` returns one byte per cell, Y then Z then X.

## Physics, vehicles and ragdolls

```java
var boxes = WorldDataFacade.collectColliders(level, entityBox.expandTowards(motion));
for (int i = 0; i < boxes.count; i++) { AABB b = boxes.box(i); /* resolve motion against b */ }
var wet = WorldDataFacade.sampleBuoyancy(level, entityBox);
var blast = WorldDataFacade.traceBlast(level, x, y, z, 12.0, 4.0);
```

- Minecraft way: `level.getBlockCollisions(entity, box)`, `Entity.updateFluidHeightAndDoPushing`, running `Explosion.explode`.
- `collectColliders` returns boxes that overlap the query, in world coordinates.
- `traceBlast` returns the blocks that would break for TNT-sized power 4.0 with a fixed ray strength; use it to preview, not to replace the explosion.

## Sound, shaders and occlusion

```java
RayHit hit = WorldDataFacade.raycast(level, listenerPos, direction, 32.0);
boolean indoors = WorldDataFacade.isIndoors(level, listenerBlockPos);
int roof = WorldDataFacade.topY(level, x, z, WorldDataFacade.HeightType.MOTION_BLOCKING);
```

- Minecraft way: `level.clip(new ClipContext(...))`, `level.canSeeSky(pos)`, `level.getHeight(...)`.
- `topY` returns `NO_HEIGHT` for unloaded chunks and never loads one.
- `raycast` returns `null` for a miss.

## Energy, solar and weather machines

```java
double sun = WorldDataFacade.solarExposure(level, panelPos);
```

- Minecraft way: `level.canSeeSky(pos.above())`, which is only yes or no.
- The result is 0.0 to 1.0 and drops for translucent blocks above (water, leaves); multiply it by your own day and weather factor.

## Fluids, tanks and pumps

```java
var pool = WorldDataFacade.measurePool(level, pumpPos, 4096);
```

- Minecraft way: your own flood fill over `level.getFluidState`.
- The cap makes it safe in the open sea; check `pool.capped()`.

## Villager, colony and profession mods

```java
for (var station : WorldDataFacade.findWorkstations(level, townHall, 48)) {
    // station.pos(), station.professionId(), station.poiTypeId()
}
```

- Minecraft way: `PoiManager.getInRange` with a job site predicate.
- Modded workstations are included because the list comes from the villager profession registry.

## Exploration, maps and locate commands

```java
WorldDataFacade.locateStructureAsync(level, "minecraft:village_plains", x, z, 100)
        .thenAccept(found -> { /* found.status(), found.pos(), found.exact() */ });
WorldDataFacade.locateBiomeAsync(level, "#minecraft:is_forest", x, y, z, 6400).thenAccept(found -> { });
```

- Minecraft way: `ChunkGenerator.findNearestMapStructure` and `ServerLevel.findClosestBiome3d`, which block the server thread.
- Check `found.status()` first. `UNAVAILABLE` means a client level.
- When the future completes, handle it on the main thread (for example by queueing a task) before touching the level.
- A structure answer with `exact() == false` is where the game would try to place the structure; confirm it with your own check if you need certainty.

## Inspection and analytics

```java
int blockEntities = WorldDataFacade.blockEntityCountInChunk(level, chunkX, chunkZ);
int chests = WorldDataFacade.blockEntityCountByType(level, minX, minY, minZ, maxX, maxY, maxZ, BlockEntityType.CHEST);
```

- Minecraft way: walking `chunk.getBlockEntities()` and comparing types.

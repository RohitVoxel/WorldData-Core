# WorldData Core drop-in files for mod authors

Put these files in your mod. They are not part of the WorldData Core jar and are not in `WorldData Core MultiLoader.zip`.

| File | What it is | Where it goes |
| --- | --- | --- |
| `WorldDataFacade.java` | The single file your code calls. No `net.wdc.core` imports. | `src/main/java/<your package>/` |
| `VersionCheckExample.java` | Shows how to log the active backend and run a quick self test. | Optional, same package |
| `CATEGORY_RECIPES.md` | Short recipes by kind of mod (machines, mobs, physics, sound, locating and more). | Read only |

## Steps

1. Copy `WorldDataFacade.java` (and `VersionCheckExample.java` if you want it) into your mod's source folder.
2. Change the first line, `package com.example.yourmod.worlddata;`, to a package that belongs to your mod, in both files. This is mandatory. Two mods that ship the same package name would share one class and one of them would break.
3. Do not add WorldData Core to your build dependencies. The facade finds it while the game starts.
4. Declare WorldData Core as optional so the loader does not require it:
   - NeoForge `neoforge.mods.toml`: a `[[dependencies.yourmodid]]` block with `modId = "worlddata_core"`, `type = "optional"`, `versionRange = "[2.0,)"`, `ordering = "AFTER"`, `side = "BOTH"`.
   - Fabric `fabric.mod.json`: `"suggests": { "worlddata_core": "*" }`.
5. Call the static methods from the thread that owns the level: the server thread for a `ServerLevel`, the client thread for a `ClientLevel`.
6. Check `WorldDataFacade.backend()` once at startup (see `VersionCheckExample.logBackend`). It says `WorldData Core 2.0` or `vanilla`.

## How it behaves

- Every method has two code paths in the same method: the WorldData Core call and plain Minecraft code. The WorldData Core call is used when WorldData Core is installed and the call was found at startup; otherwise the Minecraft code runs. You never write an `if`.
- A call that throws (for example because a newer WorldData Core changed a signature) is reported once on standard error, and every call that fails this way returns the Minecraft answer instead.
- Calls with no Minecraft equivalent return a safe answer without WorldData Core: `neighborVersionStamp` returns a new value every time (so a machine that compares stamps rescans), `changedSectionMask` returns `-1L` (everything changed), `canStepBetween` returns `WorldDataFacade.STEP_UNSUPPORTED`.
- `WorldDataFacade.failedBindings()` lists the WorldData Core calls that were not found. Empty means everything bound.
- Written for Minecraft 1.21.1 with Mojang mappings and the WorldData Core 2.x API.

## Differences you should know about

- `raycast` with WorldData Core walks voxels and stops on solid blocks; the Minecraft fallback uses real collision shapes. Partial blocks (slabs, stairs) can therefore give slightly different hit points.
- `findWorkstations` with WorldData Core reads loaded chunks only. The Minecraft fallback reads the point of interest manager and needs a `ServerLevel`.
- `locateStructureAsync` with WorldData Core returns a placement candidate (`exact` is `false`) without loading chunks; the Minecraft fallback runs the normal search on the calling thread and returns at once with an exact result. `locateBiomeAsync` gives the same answer on both paths.
- `traceBlast` uses a fixed ray strength (the average of vanilla's random range) on both paths so the answer is repeatable.
- `topY` returns `WorldDataFacade.NO_HEIGHT` for a chunk that is not loaded on both paths. It never loads a chunk.

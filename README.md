# WorldData Core

WorldData Core is a read-only world query library for Minecraft mods. It reads blocks, light, heights and biomes straight from the chunks Minecraft has already loaded, and gives other mods one shared API for fast scans and spatial queries.

**It is not a performance mod.** On its own it does nothing: it only helps when another mod calls its API. It never loads or generates chunks, never writes blocks, and keeps no copy of the world.

| | |
|---|---|
| Version | 2.0.0 (API 2.0) |
| Minecraft | 1.21.1 |
| Loaders | Fabric (Loader 0.19.2+ and Fabric API), NeoForge 21.1.x |
| Java | 21 |
| Mod id | `worlddata_core` |

---

### 🖥️ Installation

Put the jar for your loader into the `mods` folder. Players only need it when another mod depends on it. Removing it never touches your world files.

### ⚡ Performance

Measured in a synthetic test mod on one PC, against a plain vanilla `getBlockState` loop:

- **Much faster:** chunk-wide `has`, `count`, `find` and `visit` calls, by hundreds to thousands of times.
- **About the same:** single block reads, lookups and matchers (roughly 1.1x to 1.5x).

**These are currently slower. Slowest first:**

- `visitColumn`: 25x slower
- `findWorkstationsInRadius`: 8x slower
- Light reads (`lightPackedAt`, `skyLightAt`, `blockLightAt`): 3x to 7x slower
- `analyzeFootprint`: 6.7x slower
- `findNextMatching`: 4x slower
- `hasAirBlock`: 3x slower
- Block entity `countInChunk`: 2.9x slower
- `solarExposure`: 2.4x slower
- `sampleGrid`: 1.8x slower
- `batchPacked` (light): 1.7x slower
- `fluidAt`: 1.6x slower
- `sampleBuoyancy` and `measurePool`: about 1.7x slower (measured on an empty answer, so treat as unreliable)
- `findSurface`: 1.4x slower
- `classifyNode`, `floodFill`, `countByTypeInBox`, `availability`: about 1.2x slower
- `probeBlockAt`, `biome`, block entity `findInBox`, `heightmap().topY`: about 5% to 10% slower

No TPS or MSPT gain over vanilla has been measured. Results depend on hardware and on how much other mods call the API.

### 🧰 For mod authors


The API lives in `net.wdc.core.api`, entry class `WDC`.

| Area | Entry point |
|---|---|
| Chunk reads and scans | `WDC.requests()`, `WDC.blocks()`, `BlockMatcher` |
| Change detection | `WDC.versions()` |
| Region queries | `WDC.spatial()`, `WDC.snapshot(...)`, `WDC.neighborhood(...)` |
| Heights and light | `chunk.heightmap()`, `WDC.light()` |
| Raycasts and maps | `WDC.raycast(...)`, `WDC.maps()` |
| Sound and environment | `WDC.acoustics()`, `WDC.environment()` |
| Physics and pathfinding | `WDC.physics()`, `WDC.navigation()` |
| Builders and terrain | `WDC.network()`, `WDC.terrain()`, `WDC.structures()` |

Rules to know:

- Live reads must run on the thread that owns the level, otherwise `WDCThreadException` is thrown.
- Unloaded chunks answer "nothing known". WorldData Core never loads them.
- Air, cave air and void air are real blocks.
- State ids are valid only inside one session. Save the block id and its properties instead.

To use WorldData Core without a hard dependency, copy the separate `WorldDataFacade.java` (see its `README_FIRST.md`). It falls back to plain Minecraft code when WorldData Core is missing.

### ⌨️ Commands and configuration

Commands start with `/worlddata`: `stats`, `help`, `palette`, `monitor`, `session`, `dump` and `gc`. Read-only commands require permission level 0 and admin/modifying commands require level 2.

The config file is `config/worlddata_core/worlddata_core.json`. Out-of-range values are clamped on load.

### 📬 Reporting Issues

Open an issue on this repository's issue tracker. Include your Minecraft, loader and WorldData Core versions and the game log.

### 📜 License

The public API (`net.wdc.core.api.*`) is MIT, see `LICENSE-API`. Everything else is LGPL-3.0-or-later, see `LICENSE` and `COPYING`.

### 🔗 Links

Test Mod:https://github.com/RohitVoxel/WorldData-Core-Test-Mod

Facade Mod:https://github.com/RohitVoxel/WorldData-Core-Facade (Not updated for V2)

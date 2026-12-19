## 2.0.0

API version 2.0. Not compatible with 1.x mods.

### Added
- Live reads straight from Minecraft's loaded chunks, with no copy of the world. Reads must run on the owning thread.
- `WDC.versions()`: chunk and section versions, `hasSectionChanged`, `regionHash`, `collectChangedInBox`, `invalidateSection`, `invalidateChunk`, `neighborVersionStamp`, `changedSectionMask`.
- `BlockMatcher` and `BlockMatchers` presets, including property matchers, `WATERLOGGED`, `POWERED` and `MATURE_CROPS`.
- Block helpers: `stateIdAt`, `batchStateIds`, `neighborMaskAt`, `probeBlockAt`, `adjacentBlockEntities`, `collectNeighborBlockEntities`.
- Palette-first scans (`has`, `count`, `find`, `visit`).
- Bulk air calls: `hasAirBlock`, `countAirBlocks`, `findAirBlocks`, `visitAirBlocks`, plus `isAirAt` and `isNonAirAt`.
- Live heights (`heightmap()`, `column()`, `sampleGrid`) and live light (`lightPackedAt`, `skyLightAt`, `blockLightAt`, `batchPacked`, `readBox`).
- `WDC.snapshot`, `WDC.regionSnapshot` and their `*Async` forms, `WDC.neighborhood`.
- `WDC.raycast` and `WDC.raycastPiercing`.
- `WDC.maps()`, `WDC.acoustics()` with `MaterialOverrides`, `WDC.environment()`, `WDC.fluids()`, `WDC.biomes()`.
- New `WDC.spatial()` calls: `scanSphereNearestFirst`, `findBorderTransitions`, `composition`, `diff`, `tallyMaterials`, `resumableCursor`, `scanShape`, `floodFill`, `floodFillVein`, `findFluidDrainOrder`, `matchTemplate`, `matchPatternRotated`, `weightedAuraScore`, `checkSymmetry`, `validateCuboid`, `auditRegionImmovables`, `findSpawnCandidates`, `checkLineOfSightBatch`, `findWorkTargetsIfChanged`, `findWorkstationsInRadius`.
- `WDC.network()`, `WDC.terrain()`, `WDC.structures()` with `locateAsync`, `WDC.blockEntities()`.
- `WDC.physics()` and `WDC.navigation()`.
- `solarExposure`, `measurePool` and `biomes().locateAsync`.
- Config: the `integrity` section and limit keys such as `maxScanRadius` and `maxRaycastDistance`.
- New capabilities for the added APIs.
- `WorldDataFacade.java` for mod authors, shipped as separate files.
- MultiLoader build: `common`, `fabric` and `neoforge`.

### Removed
- Chunk mirror, cache and disk spill files.
- Tick-budget governor, request queues and `requests().drainWaiting`.
- Change feed `WDC.changes()`. Use `WDC.versions()` instead.
- Hot sections, pins and the vanilla read redirect.
- The STALE and acquiring states. Freshness is now `LIVE` or `UNAVAILABLE`.
- Light snapshots and their end-of-tick pump. Other threads now get `UNAVAILABLE`.
- `WDCBlockQuery`.
- Reads from non-owning threads.
- Config sections `acquire`, `remote`, `performance`, `capacity`, `budget` and `hot`.
- Commands other than `stats`, `help`, `palette`, `monitor`, `session`, `dump` and `gc`.
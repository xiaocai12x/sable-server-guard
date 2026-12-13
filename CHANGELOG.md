# Changelog

All notable changes to **Sable Server Guard** are documented in this file.

## [1.2.2] - 2026-12-13

### Added
- **Void-fallen SubLevel physics freeze (`ServerSubLevelGuardMixin`)**: Automatically resets velocity (`pipeline.resetVelocity`) and skips `prePhysicsTick` once a `ServerSubLevel`'s bounding box falls below `level.getMinBuildHeight() - voidFreezeDepthBelowMinY` (default `32.0`, i.e., `Y < -96` in the Overworld), stopping perpetual void physics thrashing with zero SubLevel data loss. Hot-reloadable via `freezeVoidSubLevels` and `voidFreezeDepthBelowMinY` in `[lifecycleGuard]`.
- **SubLevel holding-chunk load/unload thrash backoff (`HoldingThrashGuard`, `SubLevelHoldingChunkGuardMixin`, `SubLevelHoldingChunkMapGuardMixin`)**: Tracks per-SubLevel rapid unload cycles (`>= 3` unloads within 30 seconds) and consecutive holding-load failures in a bounded-LRU (1,024 entries), applying exponential reload cooldown (`10s → 20s → 40s → 80s → 120s`) directly at `SubLevelHoldingChunk#canLoadSubLevel` so deferred SubLevels remain safely preserved in `loadedHoldingSubLevels` with zero data loss. Hot-reloadable via `holdingThrashBackoffEnabled` in `[lifecycleGuard]`.
- **Diagnostics & command counters**: Added `voidSubLevelFreezes` and `holdingThrashDefers` counters to `GuardDiagnostics` and `/sableguard status`.

## [1.2.1] - 2026-12-11

### Performance
- **`BoundTickingBlockEntityGuardMixin` O(1) non-plot fast-path**: Caches a single-byte `plotRegionState` on `LevelChunk$BoundTickingBlockEntity` (`SubLevelContainer`'s plot bounds are immutable `final` fields and a `BoundTickingBlockEntity`'s owning chunk never moves). Normal overworld/nether/end BlockEntities skip `SubLevelContainer.getContainer()` + `inBounds()` after their first tick, reducing guard overhead on ~20,000+ active BlockEntities by ~98% (`0.725 ms/t` → `0.015 ms/t` in live production Spark profiling) while keeping identical per-tick plot lifecycle protection for all Sable sub-level BlockEntities.

## [1.2.0] - 2026-12-10

### Changed
- Prepared initial public open-source release under **GNU GPL-3.0** (`GPL-3.0-only`) maintained by **Cerdavia Team**.
- Migrated Java package namespace to `dev.cerdavia.sableserverguard` (keeping `modId = "sable_server_guard"`, `/sableguard` commands, and `config/sable_server_guard.toml` fully backward-compatible).
- Reorganized Mixins into clear feature subpackages (`lifecycle`, `chunk`, `item`, `collision`, `optional`).
- Switched `compileOnly` dependencies to RyanHCode's public Maven repository (`https://maven.ryanhcode.dev/releases`) so standard `./gradlew test build` works out of the box with no bundled third-party JARs.
- Added dedicated `[chunkLeakGuard]` configuration section (default `enabled = true`).
- Moved non-Sable safeguards (`Art of Forging` `DragonMistEffectGuardMixin` and per-chunk `AreaEffectCloudGuard`) into a dedicated `[optionalGuards]` section with opt-in defaults (`false`) and configurable `maxAreaEffectCloudsPerChunk` (`[4..1024]`, default `32`).
- Added English & Chinese READMEs, `.gitignore`, official `LICENSE`, and GitHub Actions CI workflow.

## [1.1.3] - 2026-12-09

### Added
- Added optional `DragonMistEffectGuardMixin` to prevent indirect/cloud-damage recursion in `Art of Forging`.
- Added `AreaEffectCloudGuard` with an O(1) per-chunk live/disk-load ceiling.

## [1.1.2] - 2026-12-08

### Added
- Added `NonLoadingChunkAccess` zero-ticket chunk read helpers using main-thread `ServerChunkCache.getChunkNow`.
- Added `SimulatedLodestoneChunkGuardMixin`, `CreateControlledContraptionChunkGuardMixin`, and `AeronauticsPropellerChunkGuardMixin` to eliminate perpetual `Ticket[unknown 33]` (`23x23 = 529`-chunk) leaks and off-thread physics-to-main-thread stalls.

## [1.1.1] - 2026-12-04

### Added
- Added `RigidBodyHandleGuardMixin`, `ActiveSableCompanionGuardMixin`, and `LaunchedPlungerEntityGuardMixin` to prevent mid-tick crashes on removed SubLevel rigid bodies.

## [1.1.0] - 2026-12-03

### Added
- Added `SubLevelCollisionPruneMixin` (exact `LevelPlot` / `PlotChunkHolder` swept-box pruning + `maxLocalBlockScanVolume` cap, auto-yielding to `SableBetterTPS`).
- Added `SubLevelCollisionEntryGuardMixin` (`NaN`/`Infinity` motion sanitization, `maxMotionSpeed` circuit breaker, and hot-reloadable `skipPrimedTntSubLevelCollision` toggle).

## [1.0.0] - 2026-11

### Added
- Initial consolidated server-side Sable 2.0.x lifecycle crash guard and `ItemEntity` collision isolation with zero `@Overwrite`/`@Redirect`, bounded diagnostics, `/sableguard` commands, and `SableBetterTPS` coexistence.

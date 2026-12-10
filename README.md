# Sable Server Guard (`sable_server_guard`)

English | [简体中文](README_zh.md)

A **server-side only** stability, crash-guard, collision-pruning, and chunk-leak protection mod for **Sable (2.0.3 – 2.0.x)** and **Create: Aeronautics / Simulated** on **Minecraft 1.21.1 / NeoForge**.

> **Maintenance Policy**: Maintained alongside the **Cerdavia** production server (`https://www.mcpsa.cn`) and provided **as-is** under **GNU GPL-3.0**. Only **NeoForge 1.21.1 + Sable 2.0.3 – 2.0.x** is targeted; ports to other mod loaders or Minecraft versions are not promised.

---

## Highlights

- **Server-side only**: Drop into the server's `mods/` folder — clients do **not** need to install or update anything.
- **Zero `@Overwrite`, zero `@Redirect`**: Built exclusively with MixinExtras `@WrapMethod` / `@WrapOperation` / `@ModifyReceiver` / `@Inject` for high modpack compatibility.
- **Automatic `SableBetterTPS` coexistence**: Detects `sablebettertps` at startup and cleanly yields overlapping container/holding-map/collision-pruning mixins while retaining all complementary guards.
- **Zero-crash optional-mod detection**: Mixins targeting `simulated`, `create`, `aeronautics`, or `art_of_forging` are automatically skipped if those mods are not present.
- **Hot-reloadable configuration & diagnostics**: Inspect counters and hot-reload runtime toggles via `/sableguard status | reload | reset-stats`.

---

## Protection Modules

### 1. Sable Lifecycle Crash Guards (`[lifecycle]`, enabled by default)
Prevents common dedicated-server crashes during SubLevel unloading, plot reuse, heat-map splits, and mid-tick removals:
- Guards stale `BoundTickingBlockEntity` tickers on removed/unloaded plots using primitive coordinates and array lookup (zero per-tick allocation).
- Prevents stale `ServerSubLevel` references from removing a newly allocated SubLevel that reused the same plot slot.
- Prevents skipped removals when adjacent SubLevels are marked removed in the same tick, and drains marked removals prior to `HoldingChunkMap.saveAll()`.
- Guards removed `RigidBodyHandle` / `ActiveSableCompanion` velocity & impulse calls and `Simulated`'s `LaunchedPlungerEntity.physicsTick` against mid-tick removed SubLevels.
- Automatically yields 3 overlapping container/holding-map mixins when `SableBetterTPS` is installed (`yieldToSableBetterTps = true`).

### 2. Perpetual `Ticket[unknown 33]` Chunk-Leak Guards (`[chunkLeakGuard]`, enabled by default)
In Minecraft 1.21.1, calling `level.isLoaded(pos)` followed by `level.getBlockState(pos)` or `level.getBlockEntity(pos)` every 1–2 ticks creates a self-renewing `TicketType.UNKNOWN (level 33)` loop after players leave, permanently pinning a **`23×23 = 529`-chunk square** per anchor until server restart.
- **`SimulatedLodestoneChunkGuardMixin`**: Routes `LodestoneTrackingMap.checkLoadedLodestonePositions` through zero-ticket `ServerChunkCache.getChunkNow`, preserving unloaded lodestone tracking entries without trapping chunks.
- **`CreateControlledContraptionChunkGuardMixin`** & **`AeronauticsPropellerChunkGuardMixin`**: Routes `ControlledContraptionEntity.getController()` and `PropellerBearingContraptionEntity.getBearingEntity()` through zero-ticket main-thread `getChunkNow`, stopping both 529-chunk propeller leaks and off-thread physics-thread stalls against the server main thread.

### 3. `ItemEntity` Collision Isolation (`[itemIsolation]`, enabled by default)
- Bypasses expensive `EntityGetter.getEntityCollisions` and Sable `SubLevelEntityCollision.collide` scans for `ItemEntity` to avoid $O(N^2 \cdot K)$ lag spikes around item-heavy Create factories.
- Preserves vanilla block collisions, world borders, item merging, player pickup, and hopper collection.

### 4. `SubLevelEntityCollision` Sweep Pruning & Circuit Breakers (`[collisionGuard]`, enabled by default)
Eliminates 60-second server watchdog hangs caused by high-speed entities (e.g., launched `PrimedTnt`) sweeping across vast empty space near small Sable SubLevels:
- **Plot-bounds pruning (`SubLevelCollisionPruneMixin`)**: Intersects swept `BlockPos.betweenClosed` iterations tightly against loaded `LevelPlot` and `PlotChunkHolder` bounds without triggering synchronous chunk loads, capped by `maxLocalBlockScanVolume` (default `65536`). Automatically yields to `SableBetterTPS`'s `SubLevelVoxelScan` when installed.
- **Entry circuit breakers (`SubLevelCollisionEntryGuardMixin`)**: Sanitizes `NaN` / `Infinity` motion vectors, bypasses extreme runaway speeds (`maxMotionSpeed`, default `128.0` blocks/tick), and offers a hot-reloadable emergency `skipPrimedTntSubLevelCollision` toggle (default `false`). Stays active alongside `SableBetterTPS`.

### 5. Optional Non-Sable Safeguards (`[optionalGuards]`, **disabled by default**)
Additional production-tested server safeguards kept opt-in so standalone Sable deployments stay untouched unless explicitly enabled:
- **`artOfForgingDragonMistGuard`** (default `false`, restart required): Prevents `Art of Forging`'s `DragonMistEffect` from recursively triggering off `AreaEffectCloud` / indirect magic damage (exponential cloud duplication watchdog crash), while keeping direct melee/ranged triggers intact. Automatically skipped if `art_of_forging` is absent.
- **`areaEffectCloudChunkCapEnabled`** (default `false`, hot-reloadable) & **`maxAreaEffectCloudsPerChunk`** (default `32`, range `4..1024`): Enforces an $O(1)$ per-chunk ceiling on live and disk-loaded `AreaEffectCloud` entities, cleanly disarming corrupted chunks on load.

---

## Requirements & Installation

- **Minecraft**: `1.21.1`
- **NeoForge**: `[21.1.228, 21.2)`
- **Sable**: `[2.0.3, 2.1)` (tested on `2.0.3` and `2.0.6`)
- **Side**: Dedicated server only (no client installation required)

1. Download `sable_server_guard-1.21.1-<version>.jar` from Releases.
2. Place it in the server's `mods/` directory and restart.
3. On first boot, `config/sable_server_guard.toml` is generated automatically (existing `1.0.x` / `1.1.x` configs upgrade in-place without overwriting user values).

---

## Commands (OP Level 4)

- `/sableguard status` — Displays active modules, `SableBetterTPS` detection, applied/skipped mixins, and live guard counters.
- `/sableguard reload` — Hot-reloads runtime options from `config/sable_server_guard.toml`.
- `/sableguard reset-stats` — Resets diagnostic counters and bounded warning rate-limiter cache.

*(Note: Command feedback text is currently in Chinese.)*

---

## Building from Source

Public compile dependencies (`sable` and `sable-companion`) are resolved automatically from RyanHCode's Maven repository — no local JARs required for standard builds and unit tests:

```bash
./gradlew test build
```

The production server JAR is written to `build/libs/sable_server_guard-1.21.1-<version>.jar` (GameTest classes and templates are automatically excluded).

### Running Isolated NeoForge GameTests (Optional)
To run the live NeoForge GameTest suite locally, place the target runtime mod JARs (e.g. `sable-neoforge-1.21.1-2.0.x.jar`, `create`, `create-aeronautics-bundled`, and optionally `curios`, `mutil`, `tetra`, `art_of_forging`) into a local `libs/` folder (gitignored), then run:

```bash
./gradlew runGameTestServer
```

---

## License

Copyright (C) 2026 Cerdavia Team.

This project is licensed under the **GNU General Public License v3.0** (`GPL-3.0-only`). See [LICENSE](LICENSE) for the full text.

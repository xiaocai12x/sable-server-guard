# Sable Server Guard (`sable_server_guard`)

[English](README.md) | 简体中文

面向 **Minecraft 1.21.1 / NeoForge** 的**纯服务端**稳定性、防崩溃、碰撞裁剪与区块防泄漏守护模组，专为 **Sable (2.0.3 – 2.0.x)** 及 **Create: Aeronautics / Simulated** 联机服打造。

> **维护说明**：本模组随 **Cerdavia（契尔达维亚）** 生产服版本同步维护（`https://www.mcpsa.cn`），基于 **GNU GPL-3.0** 协议按原样（as-is）开源提供。仅面向 **NeoForge 1.21.1 + Sable 2.0.3 – 2.0.x**，不承诺适配其他加载器或游戏版本。

---

## 核心特性

- **纯服务端生效**：直接放入服务端 `mods/` 即可，**玩家客户端无需安装或更新**。
- **零 `@Overwrite`、零 `@Redirect`**：全部采用 MixinExtras `@WrapMethod` / `@WrapOperation` / `@ModifyReceiver` / `@Inject`，最大程度避免与其他模组冲突。
- **自动兼容 `SableBetterTPS`**：启动时自动检测 `sablebettertps`，当 `yieldToSableBetterTps = true` 时自动退让 4 个重叠 Mixin，同时保留其余全部互补防护。
- **按需可选模组探测**：针对 `simulated`、`create`、`aeronautics`、`art_of_forging` 的 Mixin 会在对应模组未安装时静默跳过，绝不因缺少可选模组崩溃。
- **热重载配置与在线诊断**：提供 `/sableguard status | reload | reset-stats` 实时查看拦截计数并热重载运行期参数。

---

## 防护模块总览

### 1. Sable 生命周期防崩（`[lifecycle]`，默认开启）
解决联机服中常见的 SubLevel 卸载、Plot 槽位复用、热力图分裂与中段移除崩溃：
- 对失效/已卸载 Plot 上的 `BoundTickingBlockEntity` 进行原始整数坐标 + 数组查表拦截（热路径零对象分配）。
- 防止旧的 `ServerSubLevel` 引用误删复用同一 Plot 槽位的新 SubLevel。
- 防止相邻标记移除的 SubLevel 被跳过，并在 `HoldingChunkMap.saveAll()` 序列化前排空待移除项。
- 兜底已移除 SubLevel 的 `RigidBodyHandle` / `ActiveSableCompanion` 速度与冲量调用，以及 `Simulated` 发射塞子（`LaunchedPlungerEntity.physicsTick`）对已移除物理体的崩溃。
- 检测到 `SableBetterTPS` 时自动退让 3 条重叠容器/持久化 Mixin。

### 2. `Ticket[unknown 33]` 永动区块泄漏防护（`[chunkLeakGuard]`，默认开启）
在 MC 1.21.1 中，凡是每 1～2 tick 执行 `level.isLoaded(pos) + level.getBlockState/getBlockEntity(pos)` 的后台轮询，都会在玩家离开后不断自我续期 `TicketType.UNKNOWN (lvl=33)`，导致每个锚点向外传播 11 圈、永久锁死一个 **`23×23 = 529` 区块** 的常驻方块直到重启。
- **`SimulatedLodestoneChunkGuardMixin`**：将 `LodestoneTrackingMap.checkLoadedLodestonePositions` 改为零票据 `ServerChunkCache.getChunkNow` 只读检查，未加载时不误删导航记录且绝不锁死区块。
- **`CreateControlledContraptionChunkGuardMixin`** 与 **`AeronauticsPropellerChunkGuardMixin`**：将 `ControlledContraptionEntity.getController()` 与 `PropellerBearingContraptionEntity.getBearingEntity()` 改为零票据主线程直读，同步消除 529 区块常驻泄漏与物理子线程高频跨线程卡等主线程。

### 3. `ItemEntity` 掉落物碰撞隔离（`[itemIsolation]`，默认开启）
- 跳过 `ItemEntity` 的 `EntityGetter.getEntityCollisions` 与 `SubLevelEntityCollision.collide`，避免机械动力厂区大量掉落物触发 $O(N^2 \cdot K)$ 卡顿尖峰。
- 完整保留原版方块碰撞、世界边界、物品合并、玩家拾取与漏斗收集行为。

### 4. `SubLevelEntityCollision` 扫掠裁剪与熔断（`[collisionGuard]`，默认开启）
根治高速实体（如高速发射的 `PrimedTnt`）在小型物理体附近扫掠巨大空气盒引发的 60 秒看门狗卡死：
- **Plot 边界精确裁剪（`SubLevelCollisionPruneMixin`）**：将 `BlockPos.betweenClosed` 严格收敛到已加载 `LevelPlot` 与 `PlotChunkHolder` 紧致边界，绝不触发同步加载未加载区块，并施加 `maxLocalBlockScanVolume`（默认 `65536`）硬上限。安装 `SableBetterTPS` 时自动退让给其 `SubLevelVoxelScan`。
- **入口熔断（`SubLevelCollisionEntryGuardMixin`）**：清洗 `NaN`/`Infinity` 非有限运动向量、拦截超速失控实体（`maxMotionSpeed`，默认 `128.0` 格/tick），并提供可热切换的 `skipPrimedTntSubLevelCollision` 应急开关（默认 `false`）。与 `SableBetterTPS` 共存时保持生效。

### 5. 可选非 Sable 防护（`[optionalGuards]`，**默认关闭**）
来自真实生产服的额外防爆保护，开源默认关闭，有需要可在配置中按需开启：
- **`artOfForgingDragonMistGuard`**（默认 `false`，需重启）：阻断 `Art of Forging` 龙息词条（`DragonMistEffect`）被药水云/间接魔法伤害递归触发导致的指数级药水云核裂变崩溃，保留正常近战与远程触发；未安装 `art_of_forging` 时自动跳过。
- **`areaEffectCloudChunkCapEnabled`**（默认 `false`，可热重载）与 **`maxAreaEffectCloudsPerChunk`**（默认 `32`，范围 `4..1024`）：对单区块存活及读盘加载的 `AreaEffectCloud` 施加 $O(1)$ 硬上限，可无损拆除已堆积数万药水云的异常区块。

---

## 环境要求与安装

- **Minecraft**：`1.21.1`
- **NeoForge**：`[21.1.228, 21.2)`
- **Sable**：`[2.0.3, 2.1)`（已在 `2.0.3` 与 `2.0.6` 实测通过）
- **安装端**：仅服务端（客户端无需安装）

1. 从 Releases 下载 `sable_server_guard-1.21.1-<version>.jar` 放入服务端 `mods/` 目录并重启。
2. 首次启动自动生成 `config/sable_server_guard.toml`（从旧版 `1.0.x` / `1.1.x` 升级时会自动保留原有配置并补全新字段）。

---

## 管理员指令（OP 等级 4）

- `/sableguard status`：查看各模块状态、`SableBetterTPS` 退让情况、已应用/跳过 Mixin 列表及实时统计计数。
- `/sableguard reload`：热重载 `config/sable_server_guard.toml` 中的运行期配置。
- `/sableguard reset-stats`：清空计数与告警限流缓存。

---

## 从源码构建

常规编译与 JUnit 5 单元测试直接从 RyanHCode 官方 Maven 拉取编译依赖，无需任何本地 JAR：

```bash
./gradlew test build
```

构建产物输出至 `build/libs/sable_server_guard-1.21.1-<version>.jar`（已自动剥离 GameTest 类与测试模板）。

### 运行本地隔离 NeoForge GameTest（可选）
如需运行实服级 GameTest，将目标运行期模组 JAR（如 `sable-neoforge-1.21.1-2.0.x.jar`、`create`、`create-aeronautics-bundled`，以及可选的 `curios`、`mutil`、`tetra`、`art_of_forging`）放入本地 `libs/` 目录（已在 `.gitignore` 中忽略）后执行：

```bash
./gradlew runGameTestServer
```

---

## 开源协议

Copyright (C) 2026 Cerdavia Team.

本项目采用 **GNU General Public License v3.0（GPL-3.0-only）** 开源许可，详见 [LICENSE](LICENSE)。

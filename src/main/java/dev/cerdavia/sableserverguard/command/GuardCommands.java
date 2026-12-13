package dev.cerdavia.sableserverguard.command;

import com.mojang.brigadier.CommandDispatcher;
import dev.cerdavia.sableserverguard.SableGuardMixinPlugin;
import dev.cerdavia.sableserverguard.SableServerGuard;
import dev.cerdavia.sableserverguard.config.ConfigManager;
import dev.cerdavia.sableserverguard.config.SableGuardConfig;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

public final class GuardCommands {
    private GuardCommands() {
    }

    public static void onRegisterCommands(final RegisterCommandsEvent event) {
        register(event.getDispatcher());
    }

    private static void register(final CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sableguard")
                .requires(source -> source.hasPermission(4))
                .then(Commands.literal("status")
                        .executes(ctx -> showStatus(ctx.getSource())))
                .then(Commands.literal("reload")
                        .executes(ctx -> reloadConfig(ctx.getSource())))
                .then(Commands.literal("reset-stats")
                        .executes(ctx -> resetStats(ctx.getSource()))));
    }

    private static int showStatus(final CommandSourceStack source) {
        final SableGuardConfig cfg = ConfigManager.get();
        final GuardDiagnostics.Snapshot snap = GuardDiagnostics.snapshot();

        source.sendSuccess(() -> Component.literal(String.format(
                "[SableServerGuard %s] SableBetterTPS=%s | 配置文件=%s",
                SableServerGuard.VERSION,
                SableGuardMixinPlugin.isSableBetterTpsDetected() ? "已检测到(自动退让重叠Mixin=" + cfg.yieldToSableBetterTps() + ")" : "未安装",
                ConfigManager.configPath()
        )), false);

        source.sendSuccess(() -> Component.literal(String.format(
                "  模块状态: lifecycle=%s | chunkLeakGuard=%s | itemIsolation=%s (entity=%s, subLevelBlock=%s) | collisionGuard=%s (nonFinite=%s, maxSpeed=%.1f, plotPrune=%s, maxVol=%d, skipTnt=%s)",
                cfg.lifecycleEnabled(),
                cfg.chunkLeakGuardEnabled(),
                cfg.itemIsolationEnabled(),
                cfg.skipEntityCollisions(),
                cfg.skipSubLevelBlockCollision(),
                cfg.collisionGuardEnabled(),
                cfg.guardNonFiniteMotion(),
                cfg.maxMotionSpeed(),
                cfg.pruneToPlotBounds(),
                cfg.maxLocalBlockScanVolume(),
                cfg.skipPrimedTntSubLevelCollision()
        )), false);

        source.sendSuccess(() -> Component.literal(String.format(
                "  可选非Sable防护(optionalGuards): dragonMist=%s | aecChunkCap=%s (cap=%d)",
                cfg.artOfForgingDragonMistGuard(),
                cfg.areaEffectCloudChunkCapEnabled(),
                cfg.maxAreaEffectCloudsPerChunk()
        )), false);

        source.sendSuccess(() -> Component.literal(String.format(
                "  已应用Mixin(%d): %s",
                SableGuardMixinPlugin.appliedMixins().size(),
                String.join(", ", SableGuardMixinPlugin.appliedMixins())
        )), false);

        if (!SableGuardMixinPlugin.skippedMixins().isEmpty()) {
            source.sendSuccess(() -> Component.literal(String.format(
                    "  已跳过Mixin(%d): %s",
                    SableGuardMixinPlugin.skippedMixins().size(),
                    String.join(", ", SableGuardMixinPlugin.skippedMixins())
            )), false);
        }

        source.sendSuccess(() -> Component.literal(String.format(
                "  生命周期与可选防护计数: 失效方块实体=%d, 重复移除忽略=%d, 旧引用拦截=%d, 孤儿索引清理=%d, 热图分裂中止=%d, 异常槽位隔离=%d, 失效刚体拦截=%d, 虚空子世界冻结=%d, 抖动退避=%d(跳过=%d), 龙息递归拦截=%d, 药水云超限丢弃=%d | 警告LRU=%d/%d",
                snap.staleBlockEntityStops(),
                snap.idempotentRemovalSkips(),
                snap.staleRemovalRefusals(),
                snap.orphanIndexCleanups(),
                snap.heatmapSplitStops(),
                snap.incompleteRemovalQuarantines(),
                snap.removedBodyGuardTrips(),
                snap.voidSubLevelFreezes(),
                snap.holdingThrashBackoffs(),
                snap.holdingThrashSkips(),
                snap.dragonMistRecursionBlocks(),
                snap.areaEffectCloudCapDrops(),
                snap.trackedWarningKeys(),
                snap.maxTrackedWarningKeys()
        )), false);

        source.sendSuccess(() -> Component.literal(String.format(
                "  碰撞熔断计数: nonFinite=%d, speedLimit=%d, volumeCap=%d | 旁路/裁剪(trackBypassCounters=%s): itemEntity=%d, itemSubLevel=%d, plotPrune=%d, skipTnt=%d, chunkReadGuard=%d",
                snap.collisionNonFiniteTrips(),
                snap.collisionSpeedLimitTrips(),
                snap.collisionVolumeCapTrips(),
                cfg.trackBypassCounters(),
                snap.entityCollisionBypasses(),
                snap.subLevelBlockCollisionBypasses(),
                snap.collisionPlotPrunes(),
                snap.collisionTntBypasses(),
                snap.chunkReadGuardHits()
        )), false);

        return 1;
    }

    private static int reloadConfig(final CommandSourceStack source) {
        final SableGuardConfig cfg = ConfigManager.reload();
        source.sendSuccess(() -> Component.literal(String.format(
                "[SableServerGuard] 已重载配置: item(entity=%s, subLevel=%s) | collision(nonFinite=%s, maxSpeed=%.1f, plotPrune=%s, maxVol=%d, skipTnt=%s) | optional(dragonMist=%s, aecCap=%s/%d) | trackBypassCounters=%s, maxWarningKeys=%d, warnCadence=%d（注: *.enabled、yieldToSableBetterTps 与 dragonMist 需重启变更 Mixin 加载）",
                cfg.skipEntityCollisions(),
                cfg.skipSubLevelBlockCollision(),
                cfg.guardNonFiniteMotion(),
                cfg.maxMotionSpeed(),
                cfg.pruneToPlotBounds(),
                cfg.maxLocalBlockScanVolume(),
                cfg.skipPrimedTntSubLevelCollision(),
                cfg.artOfForgingDragonMistGuard(),
                cfg.areaEffectCloudChunkCapEnabled(),
                cfg.maxAreaEffectCloudsPerChunk(),
                cfg.trackBypassCounters(),
                cfg.maxTrackedWarningKeys(),
                cfg.warnEveryNOccurrences()
        )), true);
        return 1;
    }

    private static int resetStats(final CommandSourceStack source) {
        GuardDiagnostics.reset();
        source.sendSuccess(() -> Component.literal("[SableServerGuard] 已重置统计计数与告警限流缓存。"), true);
        return 1;
    }
}

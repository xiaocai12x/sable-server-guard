package dev.cerdavia.sableserverguard.mixin.collision;

import com.llamalad7.mixinextras.injector.ModifyReceiver;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.api.math.LevelReusedVectors;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.entity_collision.SubLevelEntityCollision;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import dev.cerdavia.sableserverguard.collision.ChainedBlockPosIterable;
import dev.cerdavia.sableserverguard.collision.CollisionBoundsGuard;
import dev.cerdavia.sableserverguard.collision.CollisionBoundsGuard.IntBox;
import dev.cerdavia.sableserverguard.config.ConfigManager;
import dev.cerdavia.sableserverguard.config.SableGuardConfig;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Prunes {@link SubLevelEntityCollision#collide}'s {@link BlockPos#betweenClosed} scan to exact loaded
 * {@link LevelPlot} chunk bounds and enforces a hard per-substep block scan volume cap.
 * <p>
 * Automatically yields via {@link dev.cerdavia.sableserverguard.MixinPolicy} when SableBetterTPS is
 * installed ({@code yieldToSableBetterTps = true}), because SableBetterTPS installs its own formal-verified
 * {@code SubLevelVoxelScan} at the same {@code BlockPos.betweenClosed} call site.
 */
@Mixin(value = SubLevelEntityCollision.class, priority = 1050, remap = false)
public abstract class SubLevelCollisionPruneMixin {
    @Unique
    private static final ThreadLocal<SubLevel> SABLE_GUARD$ACTIVE_SUBLEVEL = new ThreadLocal<>();

    @ModifyReceiver(
            method = "collide(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Ldev/ryanhcode/sable/api/math/LevelReusedVectors;)Ldev/ryanhcode/sable/sublevel/entity_collision/SubLevelEntityCollision$CollisionInfo;",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/sublevel/SubLevel;logicalPose()Ldev/ryanhcode/sable/companion/math/Pose3d;",
                    ordinal = 0
            ),
            require = 1,
            remap = false
    )
    private static SubLevel sableGuard$captureActiveSubLevel(final SubLevel subLevel) {
        SABLE_GUARD$ACTIVE_SUBLEVEL.set(subLevel);
        return subLevel;
    }

    @WrapOperation(
            method = "collide(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Ldev/ryanhcode/sable/api/math/LevelReusedVectors;)Ldev/ryanhcode/sable/sublevel/entity_collision/SubLevelEntityCollision$CollisionInfo;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/core/BlockPos;betweenClosed(Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/BlockPos;)Ljava/lang/Iterable;"
            ),
            require = 1,
            remap = false
    )
    private static Iterable<BlockPos> sableGuard$pruneSubLevelBlockScan(
            final BlockPos first,
            final BlockPos second,
            final Operation<Iterable<BlockPos>> original
    ) {
        final SubLevel subLevel = SABLE_GUARD$ACTIVE_SUBLEVEL.get();
        SABLE_GUARD$ACTIVE_SUBLEVEL.remove();
        if (subLevel == null) {
            return original.call(first, second);
        }

        final SableGuardConfig cfg = ConfigManager.get();
        if (!cfg.collisionGuardEnabled()) {
            return original.call(first, second);
        }

        final IntBox raw = CollisionBoundsGuard.normalize(
                first.getX(), first.getY(), first.getZ(),
                second.getX(), second.getY(), second.getZ()
        );
        final Level level = subLevel.getLevel();
        IntBox clamped = CollisionBoundsGuard.clampY(raw, level.getMinBuildHeight(), level.getMaxBuildHeight() - 1);
        if (clamped == null) {
            GuardDiagnostics.recordCollisionPlotPrune();
            return Collections.emptyList();
        }

        final int maxVolume = cfg.maxLocalBlockScanVolume();
        if (cfg.pruneToPlotBounds() && !level.isClientSide) {
            final LevelPlot plot = subLevel.getPlot();
            final BoundingBox3ic plotBox = plot.getBoundingBox();
            if (plotBox == null) {
                GuardDiagnostics.recordCollisionPlotPrune();
                return Collections.emptyList();
            }
            final IntBox plotIntBox = new IntBox(
                    plotBox.minX(), plotBox.minY(), plotBox.minZ(),
                    plotBox.maxX(), plotBox.maxY(), plotBox.maxZ()
            );
            clamped = CollisionBoundsGuard.intersect(clamped, plotIntBox);
            if (clamped == null) {
                GuardDiagnostics.recordCollisionPlotPrune();
                return Collections.emptyList();
            }

            // Intersect with each loaded PlotChunkHolder so LevelAccelerator can NEVER fall back to
            // synchronous level.getChunk() on unloaded chunks (even for L-shaped or sparse multi-chunk plots).
            IntBox singleHolderBox = null;
            List<IntBox> multiHolderBoxes = null;
            long totalVolume = 0L;

            for (final PlotChunkHolder holder : plot.getLoadedChunks()) {
                if (holder == null || holder.getChunk() == null) {
                    continue;
                }
                final BoundingBox3ic hb = holder.getBoundingBox();
                if (hb == null) {
                    continue;
                }
                final ChunkPos pos = holder.getPos();
                final IntBox hit = CollisionBoundsGuard.intersectChunkLocalHolder(
                        clamped,
                        pos.getMinBlockX(),
                        pos.getMinBlockZ(),
                        hb.minX(), hb.minY(), hb.minZ(),
                        hb.maxX(), hb.maxY(), hb.maxZ()
                );
                if (hit == null) {
                    continue;
                }
                totalVolume = CollisionBoundsGuard.saturatingAdd(totalVolume, hit.volume());
                if (totalVolume > maxVolume) {
                    GuardDiagnostics.recordCollisionVolumeCapTrip();
                    GuardDiagnostics.warnLimited(
                            "collision:volume:" + subLevel.getUniqueId(),
                            "Aborted SubLevelEntityCollision block scan on SubLevel {} (prunedVolume={} > maxLocalBlockScanVolume={})",
                            subLevel.getUniqueId(),
                            totalVolume,
                            maxVolume
                    );
                    return Collections.emptyList();
                }
                if (singleHolderBox == null && multiHolderBoxes == null) {
                    singleHolderBox = hit;
                } else {
                    if (multiHolderBoxes == null) {
                        multiHolderBoxes = new ArrayList<>(4);
                        multiHolderBoxes.add(singleHolderBox);
                        singleHolderBox = null;
                    }
                    multiHolderBoxes.add(hit);
                }
            }

            if (singleHolderBox == null && multiHolderBoxes == null) {
                GuardDiagnostics.recordCollisionPlotPrune();
                return Collections.emptyList();
            }

            if (singleHolderBox != null) {
                if (!singleHolderBox.equals(raw)) {
                    GuardDiagnostics.recordCollisionPlotPrune();
                }
                return original.call(
                        new BlockPos(singleHolderBox.minX(), singleHolderBox.minY(), singleHolderBox.minZ()),
                        new BlockPos(singleHolderBox.maxX(), singleHolderBox.maxY(), singleHolderBox.maxZ())
                );
            }

            GuardDiagnostics.recordCollisionPlotPrune();
            return new ChainedBlockPosIterable(multiHolderBoxes, original);
        }

        // Fallback when pruneToPlotBounds is disabled (or client-side): still enforce hard volume cap.
        final long volume = clamped.volume();
        if (volume > maxVolume) {
            GuardDiagnostics.recordCollisionVolumeCapTrip();
            GuardDiagnostics.warnLimited(
                    "collision:volume:" + subLevel.getUniqueId(),
                    "Aborted SubLevelEntityCollision block scan on SubLevel {} (volume={} > maxLocalBlockScanVolume={})",
                    subLevel.getUniqueId(),
                    volume,
                    maxVolume
            );
            return Collections.emptyList();
        }
        if (!clamped.equals(raw)) {
            GuardDiagnostics.recordCollisionPlotPrune();
            return original.call(
                    new BlockPos(clamped.minX(), clamped.minY(), clamped.minZ()),
                    new BlockPos(clamped.maxX(), clamped.maxY(), clamped.maxZ())
            );
        }
        return original.call(first, second);
    }

    @Inject(
            method = "collide(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Ldev/ryanhcode/sable/api/math/LevelReusedVectors;)Ldev/ryanhcode/sable/sublevel/entity_collision/SubLevelEntityCollision$CollisionInfo;",
            at = @At("RETURN"),
            require = 1,
            remap = false
    )
    private static void sableGuard$clearActiveSubLevelOnReturn(
            final Entity entity,
            final Vec3 requestedMotion,
            final Vec3 inheritedMotion,
            final LevelReusedVectors sink,
            final CallbackInfoReturnable<SubLevelEntityCollision.CollisionInfo> cir
    ) {
        SABLE_GUARD$ACTIVE_SUBLEVEL.remove();
    }
}

package dev.cerdavia.sableserverguard.mixin.collision;

import dev.ryanhcode.sable.api.math.LevelReusedVectors;
import dev.ryanhcode.sable.sublevel.entity_collision.SubLevelEntityCollision;
import dev.cerdavia.sableserverguard.collision.CollisionBoundsGuard;
import dev.cerdavia.sableserverguard.config.ConfigManager;
import dev.cerdavia.sableserverguard.config.SableGuardConfig;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Entry circuit breakers for {@link SubLevelEntityCollision#collide}:
 * <ul>
 *     <li>Guards against {@code NaN}/{@code Infinity} motion vectors (which bypass Sable's volume check).</li>
 *     <li>Guards against extreme runaway motion speeds (configurable via {@code collisionGuard.maxMotionSpeed}).</li>
 *     <li>Provides an optional hot-reloadable emergency toggle for {@link PrimedTnt}.</li>
 * </ul>
 * Intentionally stays active even when SableBetterTPS is installed because SableBetterTPS does not enforce
 * non-finite motion or extreme-speed entry guards.
 */
@Mixin(value = SubLevelEntityCollision.class, priority = 1040, remap = false)
public abstract class SubLevelCollisionEntryGuardMixin {
    @Inject(
            method = "collide(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Ldev/ryanhcode/sable/api/math/LevelReusedVectors;)Ldev/ryanhcode/sable/sublevel/entity_collision/SubLevelEntityCollision$CollisionInfo;",
            at = @At("HEAD"),
            cancellable = true,
            require = 1,
            remap = false
    )
    private static void sableGuard$guardCollisionEntry(
            final Entity entity,
            final Vec3 requestedMotion,
            final Vec3 inheritedMotion,
            final LevelReusedVectors sink,
            final CallbackInfoReturnable<SubLevelEntityCollision.CollisionInfo> cir
    ) {
        final SableGuardConfig cfg = ConfigManager.get();
        if (!cfg.collisionGuardEnabled()) {
            return;
        }

        final boolean requestedFinite = requestedMotion == null
                || CollisionBoundsGuard.isFiniteVector(requestedMotion.x, requestedMotion.y, requestedMotion.z);
        final boolean inheritedFinite = inheritedMotion == null
                || CollisionBoundsGuard.isFiniteVector(inheritedMotion.x, inheritedMotion.y, inheritedMotion.z);

        if (cfg.guardNonFiniteMotion() && (!requestedFinite || !inheritedFinite)) {
            GuardDiagnostics.recordCollisionNonFiniteTrip();
            final String typeKey = entity == null ? "null" : entity.getType().toShortString();
            GuardDiagnostics.warnLimited(
                    "collision:nonfinite:" + typeKey,
                    "Bypassed SubLevelEntityCollision.collide for {} due to non-finite motion (requested={}, inherited={})",
                    typeKey,
                    requestedMotion,
                    inheritedMotion
            );
            final SubLevelEntityCollision.CollisionInfo info = new SubLevelEntityCollision.CollisionInfo();
            info.motion = requestedFinite ? (requestedMotion == null ? Vec3.ZERO : requestedMotion) : Vec3.ZERO;
            cir.setReturnValue(info);
            return;
        }

        if (cfg.skipPrimedTntSubLevelCollision() && entity instanceof PrimedTnt) {
            GuardDiagnostics.recordCollisionTntBypass();
            final SubLevelEntityCollision.CollisionInfo info = new SubLevelEntityCollision.CollisionInfo();
            info.motion = requestedMotion;
            cir.setReturnValue(info);
            return;
        }

        final double maxSpeed = cfg.maxMotionSpeed();
        if (maxSpeed > 0.0D) {
            final boolean requestedOver = requestedMotion != null
                    && CollisionBoundsGuard.exceedsSpeedLimit(requestedMotion.x, requestedMotion.y, requestedMotion.z, maxSpeed);
            final boolean inheritedOver = inheritedMotion != null
                    && CollisionBoundsGuard.exceedsSpeedLimit(inheritedMotion.x, inheritedMotion.y, inheritedMotion.z, maxSpeed);
            if (requestedOver || inheritedOver) {
                GuardDiagnostics.recordCollisionSpeedLimitTrip();
                final String typeKey = entity == null ? "null" : entity.getType().toShortString();
                final double reqLen = requestedMotion == null ? 0.0D : requestedMotion.length();
                final double inhLen = inheritedMotion == null ? 0.0D : inheritedMotion.length();
                GuardDiagnostics.warnLimited(
                        "collision:speed:" + typeKey,
                        "Bypassed SubLevelEntityCollision.collide for {} exceeding maxMotionSpeed={} (requestedLen={}, inheritedLen={})",
                        typeKey,
                        maxSpeed,
                        String.format("%.2f", reqLen),
                        String.format("%.2f", inhLen)
                );
                final SubLevelEntityCollision.CollisionInfo info = new SubLevelEntityCollision.CollisionInfo();
                info.motion = requestedMotion;
                cir.setReturnValue(info);
            }
        }
    }
}

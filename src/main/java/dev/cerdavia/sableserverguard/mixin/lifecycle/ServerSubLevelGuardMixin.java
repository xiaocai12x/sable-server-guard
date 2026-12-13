package dev.cerdavia.sableserverguard.mixin.lifecycle;

import dev.cerdavia.sableserverguard.config.ConfigManager;
import dev.cerdavia.sableserverguard.config.SableGuardConfig;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import dev.ryanhcode.sable.api.physics.PhysicsPipeline;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.system.SubLevelPhysicsSystem;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ServerSubLevel.class, priority = 1050, remap = false)
public abstract class ServerSubLevelGuardMixin {
    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true, require = 1)
    private void sableGuard$skipRemovedTick(final CallbackInfo ci) {
        if (((ServerSubLevel) (Object) this).isRemoved()) {
            ci.cancel();
        }
    }

    @Inject(method = "prePhysicsTick", at = @At("HEAD"), cancellable = true, require = 1)
    private void sableGuard$freezeVoidFallenSubLevelPhysics(
            final SubLevelPhysicsSystem system,
            final RigidBodyHandle handle,
            final double dt,
            final CallbackInfo ci
    ) {
        final ServerSubLevel self = (ServerSubLevel) (Object) this;
        if (self.isRemoved()) {
            ci.cancel();
            return;
        }
        final SableGuardConfig cfg = ConfigManager.get();
        if (!cfg.isVoidSubLevelFreezeActive()) {
            return;
        }
        final ServerLevel level = self.getLevel();
        final BoundingBox3dc bbox = self.boundingBox();
        if (level == null || bbox == null) {
            return;
        }
        final double freezeThresholdY = level.getMinBuildHeight() - cfg.voidFreezeDepthBelowMinY();
        if (bbox.maxY() < freezeThresholdY) {
            if (system != null) {
                final PhysicsPipeline pipeline = system.getPipeline();
                if (pipeline != null) {
                    pipeline.resetVelocity(self);
                }
            }
            GuardDiagnostics.recordVoidSubLevelFreeze();
            GuardDiagnostics.warnLimited(
                    "void-sublevel:" + self.getUniqueId(),
                    "Froze void-fallen sub-level {} below y={} (maxY={}) to stop void physics thrashing",
                    self.getUniqueId(),
                    freezeThresholdY,
                    bbox.maxY()
            );
            ci.cancel();
        }
    }
}

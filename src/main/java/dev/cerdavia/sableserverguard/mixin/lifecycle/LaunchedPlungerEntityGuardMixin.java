package dev.cerdavia.sableserverguard.mixin.lifecycle;

import com.llamalad7.mixinextras.sugar.Local;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Guards Simulated's {@code LaunchedPlungerEntity.physicsTick} against removed primary or peer
 * {@link ServerSubLevel} rigid bodies.
 * <p>
 * Applied conditionally via {@link dev.cerdavia.sableserverguard.MixinPolicy} only when
 * {@code simulated} is installed. Prevents both {@code Body has been removed} in velocity/force
 * calls and {@code Constraint validation failed} in {@code PhysicsPipeline.addConstraint}.
 */
@Pseudo
@Mixin(
        targets = "dev.simulated_team.simulated.content.entities.launched_plunger.LaunchedPlungerEntity",
        priority = 1100,
        remap = false
)
public abstract class LaunchedPlungerEntityGuardMixin {
    @Inject(
            method = "physicsTick(Ldev/ryanhcode/sable/sublevel/ServerSubLevel;Ldev/ryanhcode/sable/api/physics/handle/RigidBodyHandle;D)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1,
            remap = false
    )
    private void sableGuard$skipPlungerTickOnRemovedPrimaryBody(
            final ServerSubLevel subLevel,
            final RigidBodyHandle handle,
            final double timeStep,
            final CallbackInfo ci
    ) {
        final Entity self = (Entity) (Object) this;
        if (self.isRemoved() || subLevel == null || subLevel.isRemoved() || handle == null || !handle.isValid()) {
            GuardDiagnostics.recordRemovedBodyGuardTrip();
            GuardDiagnostics.warnLimited(
                    "removed-body-plunger-primary-" + (subLevel != null ? subLevel.getUniqueId() : "null"),
                    "Skipped LaunchedPlungerEntity.physicsTick for removed plunger/body (plungerRemoved={}, subLevel={})",
                    self.isRemoved(),
                    subLevel != null ? subLevel.getUniqueId() : "null"
            );
            ci.cancel();
        }
    }

    @Inject(
            method = "physicsTick(Ldev/ryanhcode/sable/sublevel/ServerSubLevel;Ldev/ryanhcode/sable/api/physics/handle/RigidBodyHandle;D)V",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/api/physics/handle/RigidBodyHandle;of(Ldev/ryanhcode/sable/sublevel/ServerSubLevel;)Ldev/ryanhcode/sable/api/physics/handle/RigidBodyHandle;",
                    remap = false
            ),
            cancellable = true,
            require = 1,
            remap = false
    )
    private void sableGuard$skipPlungerTickOnRemovedPeerBody(
            final ServerSubLevel subLevel,
            final RigidBodyHandle handle,
            final double timeStep,
            final CallbackInfo ci,
            @Local(ordinal = 1) final ServerSubLevel otherSubLevel
    ) {
        if (otherSubLevel != null && otherSubLevel.isRemoved()) {
            GuardDiagnostics.recordRemovedBodyGuardTrip();
            GuardDiagnostics.warnLimited(
                    "removed-body-plunger-peer-" + otherSubLevel.getUniqueId(),
                    "Skipped LaunchedPlungerEntity.physicsTick because peer ServerSubLevel {} is already removed",
                    otherSubLevel.getUniqueId()
            );
            ci.cancel();
        }
    }
}

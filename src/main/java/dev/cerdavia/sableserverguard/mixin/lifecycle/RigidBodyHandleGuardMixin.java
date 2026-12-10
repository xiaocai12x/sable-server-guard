package dev.cerdavia.sableserverguard.mixin.lifecycle;

import dev.ryanhcode.sable.api.physics.PhysicsPipelineBody;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Guards every pipeline-calling method on {@link RigidBodyHandle} against removed physics bodies.
 * <p>
 * In Sable 2.0.3, {@code RapierPhysicsPipeline.assertBodyValid} throws an uncaught
 * {@code RuntimeException("Body has been removed")} whenever any caller queries velocity or applies
 * impulses/teleport to a handle whose underlying {@link PhysicsPipelineBody} was already marked removed
 * earlier in the same tick before {@code processSubLevelRemovals()} drains it.
 */
@Mixin(value = RigidBodyHandle.class, priority = 1100, remap = false)
public abstract class RigidBodyHandleGuardMixin {
    @Shadow @Final private PhysicsPipelineBody body;

    @Shadow public abstract boolean isValid();

    @Unique
    private boolean sableGuard$isRemovedBody(final String op) {
        if (this.body != null && this.isValid()) {
            return false;
        }
        GuardDiagnostics.recordRemovedBodyGuardTrip();
        GuardDiagnostics.warnLimited(
                "removed-rigid-body-" + op,
                "Blocked RigidBodyHandle.{} on already-removed physics body {}",
                op,
                this.body
        );
        return true;
    }

    @Inject(
            method = "getLinearVelocity()Lorg/joml/Vector3dc;",
            at = @At("HEAD"),
            cancellable = true,
            require = 1
    )
    private void sableGuard$guardGetLinearVelocity(final CallbackInfoReturnable<Vector3dc> cir) {
        if (this.sableGuard$isRemovedBody("getLinearVelocity")) {
            cir.setReturnValue(new Vector3d());
        }
    }

    @Inject(
            method = "getLinearVelocity(Lorg/joml/Vector3d;)Lorg/joml/Vector3d;",
            at = @At("HEAD"),
            cancellable = true,
            require = 1
    )
    private void sableGuard$guardGetLinearVelocityDest(final Vector3d dest, final CallbackInfoReturnable<Vector3d> cir) {
        if (this.sableGuard$isRemovedBody("getLinearVelocity(dest)")) {
            cir.setReturnValue(dest != null ? dest.zero() : new Vector3d());
        }
    }

    @Inject(
            method = "getAngularVelocity()Lorg/joml/Vector3dc;",
            at = @At("HEAD"),
            cancellable = true,
            require = 1
    )
    private void sableGuard$guardGetAngularVelocity(final CallbackInfoReturnable<Vector3dc> cir) {
        if (this.sableGuard$isRemovedBody("getAngularVelocity")) {
            cir.setReturnValue(new Vector3d());
        }
    }

    @Inject(
            method = "getAngularVelocity(Lorg/joml/Vector3d;)Lorg/joml/Vector3d;",
            at = @At("HEAD"),
            cancellable = true,
            require = 1
    )
    private void sableGuard$guardGetAngularVelocityDest(final Vector3d dest, final CallbackInfoReturnable<Vector3d> cir) {
        if (this.sableGuard$isRemovedBody("getAngularVelocity(dest)")) {
            cir.setReturnValue(dest != null ? dest.zero() : new Vector3d());
        }
    }

    @Inject(
            method = "applyImpulseAtPoint(Lorg/joml/Vector3dc;Lorg/joml/Vector3dc;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1
    )
    private void sableGuard$guardApplyImpulseJoml(final Vector3dc pos, final Vector3dc impulse, final CallbackInfo ci) {
        if (this.sableGuard$isRemovedBody("applyImpulseAtPoint")) {
            ci.cancel();
        }
    }

    @Inject(
            method = "applyImpulseAtPoint(Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1
    )
    private void sableGuard$guardApplyImpulseVec3(final Vec3 pos, final Vec3 impulse, final CallbackInfo ci) {
        if (this.sableGuard$isRemovedBody("applyImpulseAtPoint(Vec3)")) {
            ci.cancel();
        }
    }

    @Inject(
            method = "applyLinearAndAngularImpulse(Lorg/joml/Vector3dc;Lorg/joml/Vector3dc;Z)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1
    )
    private void sableGuard$guardApplyLinearAndAngularImpulse(
            final Vector3dc linear,
            final Vector3dc angular,
            final boolean wakeUp,
            final CallbackInfo ci
    ) {
        if (this.sableGuard$isRemovedBody("applyLinearAndAngularImpulse")) {
            ci.cancel();
        }
    }

    @Inject(
            method = "addLinearAndAngularVelocity(Lorg/joml/Vector3dc;Lorg/joml/Vector3dc;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1
    )
    private void sableGuard$guardAddLinearAndAngularVelocity(
            final Vector3dc linear,
            final Vector3dc angular,
            final CallbackInfo ci
    ) {
        if (this.sableGuard$isRemovedBody("addLinearAndAngularVelocity")) {
            ci.cancel();
        }
    }

    @Inject(
            method = "teleport(Lorg/joml/Vector3dc;Lorg/joml/Quaterniondc;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1
    )
    private void sableGuard$guardTeleport(final Vector3dc pos, final Quaterniondc rot, final CallbackInfo ci) {
        if (this.sableGuard$isRemovedBody("teleport")) {
            ci.cancel();
        }
    }
}

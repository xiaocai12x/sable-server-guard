package dev.cerdavia.sableserverguard.mixin.lifecycle;

import dev.ryanhcode.sable.ActiveSableCompanion;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Guards {@link ActiveSableCompanion#getVelocity(Level, SubLevelAccess, Vector3dc, Vector3d)}
 * when queried against a {@link ServerSubLevel} that has already been marked removed or whose
 * container is unavailable.
 */
@Mixin(value = ActiveSableCompanion.class, priority = 1100, remap = false)
public abstract class ActiveSableCompanionGuardMixin {
    @Inject(
            method = "getVelocity(Lnet/minecraft/world/level/Level;Ldev/ryanhcode/sable/companion/SubLevelAccess;Lorg/joml/Vector3dc;Lorg/joml/Vector3d;)Lorg/joml/Vector3d;",
            at = @At("HEAD"),
            cancellable = true,
            require = 1
    )
    private void sableGuard$guardRemovedServerSubLevelVelocity(
            final Level level,
            final SubLevelAccess subLevel,
            final Vector3dc pos,
            final Vector3d dest,
            final CallbackInfoReturnable<Vector3d> cir
    ) {
        if (subLevel == null) {
            cir.setReturnValue(dest != null ? dest.zero() : new Vector3d());
            return;
        }
        if (subLevel instanceof final ServerSubLevel serverSubLevel) {
            if (serverSubLevel.isRemoved()) {
                GuardDiagnostics.recordRemovedBodyGuardTrip();
                GuardDiagnostics.warnLimited(
                        "removed-velocity-sublevel-" + serverSubLevel.getUniqueId(),
                        "Blocked ActiveSableCompanion.getVelocity on already-removed ServerSubLevel {}",
                        serverSubLevel.getUniqueId()
                );
                cir.setReturnValue(dest != null ? dest.zero() : new Vector3d());
                return;
            }
            if (!(level instanceof final ServerLevel serverLevel)) {
                cir.setReturnValue(dest != null ? dest.zero() : new Vector3d());
                return;
            }
            final ServerSubLevelContainer container = SubLevelContainer.getContainer(serverLevel);
            if (container == null || container.physicsSystem() == null) {
                GuardDiagnostics.recordRemovedBodyGuardTrip();
                GuardDiagnostics.warnLimited(
                        "missing-container-velocity-" + serverSubLevel.getUniqueId(),
                        "Blocked ActiveSableCompanion.getVelocity because ServerSubLevelContainer is unavailable for {}",
                        serverSubLevel.getUniqueId()
                );
                cir.setReturnValue(dest != null ? dest.zero() : new Vector3d());
            }
        }
    }
}

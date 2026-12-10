package dev.cerdavia.sableserverguard.mixin.lifecycle;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.cerdavia.sableserverguard.access.ContainerRemovalAccess;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ServerSubLevelContainer.class, priority = 1050, remap = false)
public abstract class ServerSubLevelContainerGuardMixin {
    @Unique
    private Set<SubLevel> sableGuard$serverRemoving;

    @Unique
    private Set<SubLevel> sableGuard$serverRemovingSet() {
        if (this.sableGuard$serverRemoving == null) {
            this.sableGuard$serverRemoving = Collections.newSetFromMap(new IdentityHashMap<>());
        }
        return this.sableGuard$serverRemoving;
    }

    @WrapMethod(method = "removeSubLevel(IILdev/ryanhcode/sable/sublevel/storage/SubLevelRemovalReason;)V")
    private void sableGuard$idempotentServerRemoval(
            final int x,
            final int z,
            final SubLevelRemovalReason reason,
            final Operation<Void> original
    ) {
        final ServerSubLevelContainer self = (ServerSubLevelContainer) (Object) this;
        final SubLevel sub = self.getSubLevel(x, z);
        if (sub == null) {
            GuardDiagnostics.recordIdempotentRemovalSkip();
            GuardDiagnostics.warnLimited(
                    "server-empty-slot:" + x + ':' + z + ':' + reason,
                    "Ignored repeated server SubLevel removal at local plot {}, {} ({})",
                    x, z, reason
            );
            return;
        }

        final Set<SubLevel> removing = this.sableGuard$serverRemovingSet();
        if (!removing.add(sub)) {
            GuardDiagnostics.recordIdempotentRemovalSkip();
            return;
        }

        try {
            original.call(x, z, reason);
        } finally {
            removing.remove(sub);
        }
    }

    @WrapOperation(
            method = "removeSubLevel(IILdev/ryanhcode/sable/sublevel/storage/SubLevelRemovalReason;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/sublevel/ServerSubLevel;deleteAllEntities()V"
            )
    )
    private void sableGuard$isolateEntityDeletionFailure(
            final ServerSubLevel subLevel,
            final Operation<Void> original
    ) {
        try {
            original.call(subLevel);
        } catch (final Throwable t) {
            if (t instanceof VirtualMachineError || t instanceof LinkageError) {
                throw (Error) t;
            }
            ((ContainerRemovalAccess) this).sableGuard$markCleanupIncomplete(subLevel);
            GuardDiagnostics.error(
                    "Entity deletion failed while removing SubLevel {}; continuing deregistration and quarantining plot slot",
                    t,
                    subLevel.getUniqueId()
            );
        }
    }
}

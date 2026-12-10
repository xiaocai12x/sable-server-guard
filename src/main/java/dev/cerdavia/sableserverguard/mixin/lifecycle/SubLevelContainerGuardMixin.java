package dev.cerdavia.sableserverguard.mixin.lifecycle;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelObserver;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import dev.ryanhcode.sable.sublevel.storage.SubLevelOccupancySavedData;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.cerdavia.sableserverguard.access.ContainerRemovalAccess;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SubLevelContainer.class, priority = 1050, remap = false)
public abstract class SubLevelContainerGuardMixin implements ContainerRemovalAccess {
    @Shadow @Final protected SubLevel[] subLevels;
    @Shadow @Final private List<SubLevel> allSubLevels;
    @Shadow @Final private Map<UUID, SubLevel> subLevelsByUUID;
    @Shadow @Final private BitSet occupancy;
    @Shadow @Final private List<SubLevelObserver> observers;
    @Shadow @Final private Level level;
    @Shadow @Final private int originX;
    @Shadow @Final private int originZ;

    @Shadow public abstract int getIndex(int x, int z);
    @Shadow public abstract SubLevel getSubLevel(int x, int z);
    @Shadow public abstract void processSubLevelRemovals();
    @Shadow public abstract void removeSubLevel(SubLevel subLevel, SubLevelRemovalReason reason);

    // Reusable per-container scratch lists to avoid per-tick ArrayList allocations.
    @Unique private final ArrayList<SubLevel> sableGuard$tickScratch = new ArrayList<>();
    @Unique private boolean sableGuard$tickScratchBusy;
    @Unique private final ArrayList<SubLevel> sableGuard$removalScratch = new ArrayList<>();
    @Unique private boolean sableGuard$removalScratchBusy;
    @Unique private final ArrayList<SubLevelObserver> sableGuard$observerScratch = new ArrayList<>();
    @Unique private boolean sableGuard$observerScratchBusy;

    @Unique private Set<SubLevel> sableGuard$containerRemoving;
    @Unique private Set<SubLevel> sableGuard$incompleteCleanup;

    @Unique
    private Set<SubLevel> sableGuard$containerRemovingSet() {
        if (this.sableGuard$containerRemoving == null) {
            this.sableGuard$containerRemoving = Collections.newSetFromMap(new IdentityHashMap<>());
        }
        return this.sableGuard$containerRemoving;
    }

    @Unique
    private Set<SubLevel> sableGuard$incompleteCleanupSet() {
        if (this.sableGuard$incompleteCleanup == null) {
            this.sableGuard$incompleteCleanup = Collections.newSetFromMap(new IdentityHashMap<>());
        }
        return this.sableGuard$incompleteCleanup;
    }

    @Override
    public void sableGuard$markCleanupIncomplete(final SubLevel subLevel) {
        this.sableGuard$incompleteCleanupSet().add(subLevel);
    }

    @Override
    public boolean sableGuard$consumeCleanupIncomplete(final SubLevel subLevel) {
        return this.sableGuard$incompleteCleanup != null && this.sableGuard$incompleteCleanup.remove(subLevel);
    }

    @WrapMethod(method = "tick()V")
    private void sableGuard$safeTick(final Operation<Void> original) {
        if (!this.allSubLevels.isEmpty()) {
            final boolean useScratch = !this.sableGuard$tickScratchBusy;
            final ArrayList<SubLevel> snapshot = useScratch ? this.sableGuard$tickScratch : new ArrayList<>(this.allSubLevels.size());
            if (useScratch) {
                this.sableGuard$tickScratchBusy = true;
            }
            snapshot.addAll(this.allSubLevels);
            try {
                for (int i = 0, n = snapshot.size(); i < n; i++) {
                    final SubLevel subLevel = snapshot.get(i);
                    if (!subLevel.isRemoved() && this.sableGuard$isRegistered(subLevel)) {
                        subLevel.tick();
                    }
                }
            } finally {
                snapshot.clear();
                if (useScratch) {
                    this.sableGuard$tickScratchBusy = false;
                }
            }
        }

        this.processSubLevelRemovals();

        if (!this.observers.isEmpty()) {
            final SubLevelContainer self = (SubLevelContainer) (Object) this;
            final boolean useScratch = !this.sableGuard$observerScratchBusy;
            final ArrayList<SubLevelObserver> obsSnapshot = useScratch ? this.sableGuard$observerScratch : new ArrayList<>(this.observers.size());
            if (useScratch) {
                this.sableGuard$observerScratchBusy = true;
            }
            obsSnapshot.addAll(this.observers);
            try {
                for (int i = 0, n = obsSnapshot.size(); i < n; i++) {
                    obsSnapshot.get(i).tick(self);
                }
            } finally {
                obsSnapshot.clear();
                if (useScratch) {
                    this.sableGuard$observerScratchBusy = false;
                }
            }
        }
    }

    @WrapMethod(method = "processSubLevelRemovals()V")
    private void sableGuard$safeProcessSubLevelRemovals(final Operation<Void> original) {
        final int size = this.allSubLevels.size();
        if (size == 0) {
            return;
        }

        // Fast path: 99.9% of ticks have zero pending removals; avoid copying allSubLevels.
        boolean needsWork = false;
        for (int i = 0; i < size; i++) {
            final SubLevel sub = this.allSubLevels.get(i);
            if (sub.isRemoved()
                    || !this.sableGuard$isRegistered(sub)
                    || (sub instanceof final ServerSubLevel serverSub && serverSub.getMassTracker().isInvalid())) {
                needsWork = true;
                break;
            }
        }
        if (!needsWork) {
            return;
        }

        final boolean useScratch = !this.sableGuard$removalScratchBusy;
        final ArrayList<SubLevel> snapshot = useScratch ? this.sableGuard$removalScratch : new ArrayList<>(size);
        if (useScratch) {
            this.sableGuard$removalScratchBusy = true;
        }
        snapshot.addAll(this.allSubLevels);
        try {
            for (int i = 0, n = snapshot.size(); i < n; i++) {
                final SubLevel subLevel = snapshot.get(i);
                if (!this.sableGuard$isRegistered(subLevel)) {
                    this.allSubLevels.remove(subLevel);
                    this.subLevelsByUUID.remove(subLevel.getUniqueId(), subLevel);
                    GuardDiagnostics.recordOrphanIndexCleanup();
                    GuardDiagnostics.warnLimited(
                            "orphan-list:" + subLevel.getUniqueId(),
                            "Removed orphaned SubLevel {} from secondary container indexes",
                            subLevel
                    );
                    continue;
                }

                if (subLevel instanceof final ServerSubLevel serverSubLevel
                        && !serverSubLevel.isRemoved()
                        && serverSubLevel.getMassTracker().isInvalid()) {
                    serverSubLevel.getPlot().destroyAllBlocks();
                    serverSubLevel.markRemoved();
                }

                if (subLevel.isRemoved()) {
                    this.removeSubLevel(subLevel, SubLevelRemovalReason.REMOVED);
                }
            }
        } finally {
            snapshot.clear();
            if (useScratch) {
                this.sableGuard$removalScratchBusy = false;
            }
        }
    }

    /**
     * Refuses to let a stale object reference remove a newer occupant of the same plot slot,
     * without overwriting the method so sibling HEAD hooks (e.g. CreateAeroFreight) remain intact.
     */
    @Inject(
            method = "removeSubLevel(Ldev/ryanhcode/sable/sublevel/SubLevel;Ldev/ryanhcode/sable/sublevel/storage/SubLevelRemovalReason;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1
    )
    private void sableGuard$validateRemovalIdentity(
            final SubLevel subLevel,
            final SubLevelRemovalReason reason,
            final CallbackInfo ci
    ) {
        final LevelPlot plot = subLevel.getPlot();
        final int x = plot.plotPos.x - this.originX;
        final int z = plot.plotPos.z - this.originZ;
        final SubLevel registered = this.getSubLevel(x, z);

        if (registered == null) {
            GuardDiagnostics.recordIdempotentRemovalSkip();
            GuardDiagnostics.warnLimited(
                    "stale-remove-empty:" + subLevel.getUniqueId(),
                    "Ignored repeated removal of already deregistered SubLevel {} ({})",
                    subLevel, reason
            );
            ci.cancel();
            return;
        }

        if (registered != subLevel) {
            GuardDiagnostics.recordStaleRemovalRefusal();
            GuardDiagnostics.warnLimited(
                    "stale-remove-reused:" + subLevel.getUniqueId(),
                    "Refused stale removal of {}; plot slot now belongs to {}",
                    subLevel, registered
            );
            ci.cancel();
        }
    }

    /**
     * Marks removed and deregisters from all container indexes first, isolates observer/plot
     * cleanup failures, and only frees the occupancy slot when cleanup completed cleanly.
     */
    @WrapMethod(method = "removeSubLevel(IILdev/ryanhcode/sable/sublevel/storage/SubLevelRemovalReason;)V")
    private void sableGuard$safeRemoveSubLevel(
            final int x,
            final int z,
            final SubLevelRemovalReason reason,
            final Operation<Void> original
    ) {
        final SubLevel subLevel = this.getSubLevel(x, z);
        if (subLevel == null) {
            GuardDiagnostics.recordIdempotentRemovalSkip();
            GuardDiagnostics.warnLimited(
                    "empty-slot:" + x + ':' + z + ':' + reason,
                    "Ignored repeated SubLevel removal at local plot {}, {} ({})",
                    x, z, reason
            );
            return;
        }

        final Set<SubLevel> removing = this.sableGuard$containerRemovingSet();
        if (!removing.add(subLevel)) {
            GuardDiagnostics.recordIdempotentRemovalSkip();
            return;
        }

        final int index = this.getIndex(x, z);
        boolean cleanupComplete = !this.sableGuard$consumeCleanupIncomplete(subLevel);

        try {
            // Make logical and container deregistration visible immediately before any callbacks run.
            subLevel.markRemoved();
            if (this.subLevels[index] == subLevel) {
                this.subLevels[index] = null;
            }
            this.allSubLevels.remove(subLevel);
            this.subLevelsByUUID.remove(subLevel.getUniqueId(), subLevel);

            final List<SubLevelObserver> observerCopy = this.observers.isEmpty()
                    ? List.of()
                    : new ArrayList<>(this.observers);
            for (int i = 0; i < observerCopy.size(); i++) {
                final SubLevelObserver observer = observerCopy.get(i);
                try {
                    observer.onSubLevelRemoved(subLevel, reason);
                } catch (final Throwable t) {
                    if (t instanceof VirtualMachineError || t instanceof LinkageError) {
                        throw (Error) t;
                    }
                    cleanupComplete = false;
                    GuardDiagnostics.error(
                            "SubLevel removal observer {} failed for {}; cleanup will continue and plot slot will be quarantined",
                            t,
                            observer.getClass().getName(), subLevel
                    );
                }
            }

            try {
                subLevel.onRemove();
            } catch (final Throwable t) {
                if (t instanceof VirtualMachineError || t instanceof LinkageError) {
                    throw (Error) t;
                }
                cleanupComplete = false;
                GuardDiagnostics.error(
                        "Plot cleanup failed for {}; object remains deregistered and plot slot will be quarantined",
                        t,
                        subLevel
                );
            }
        } finally {
            removing.remove(subLevel);
            if (reason == SubLevelRemovalReason.REMOVED && this.subLevels[index] == null) {
                if (cleanupComplete) {
                    this.occupancy.clear(index);
                } else {
                    // Keep occupancy bit set so a partially released plot slot cannot be immediately overwritten.
                    this.occupancy.set(index);
                    GuardDiagnostics.recordIncompleteRemovalQuarantine();
                }
                if (this.level instanceof final ServerLevel serverLevel) {
                    SubLevelOccupancySavedData.getOrLoad(serverLevel).setDirty();
                }
            }
        }
    }

    @Unique
    private boolean sableGuard$isRegistered(final SubLevel subLevel) {
        final LevelPlot plot = subLevel.getPlot();
        final int x = plot.plotPos.x - this.originX;
        final int z = plot.plotPos.z - this.originZ;
        return this.getSubLevel(x, z) == subLevel;
    }
}

package dev.cerdavia.sableserverguard.mixin.lifecycle;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.heat.SubLevelHeatMapManager;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SubLevelHeatMapManager.class, priority = 1050, remap = false)
public abstract class SubLevelHeatMapManagerGuardMixin {
    @Shadow @Final private ServerSubLevel subLevel;

    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true, require = 1)
    private void sableGuard$skipRemovedHeatMap(final CallbackInfo ci) {
        if (this.subLevel.isRemoved()) {
            ci.cancel();
        }
    }

    @Inject(
            method = "split()V",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/api/SubLevelAssemblyHelper;assembleBlocks(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Ljava/lang/Iterable;Ldev/ryanhcode/sable/companion/math/BoundingBox3ic;)Ldev/ryanhcode/sable/sublevel/ServerSubLevel;"
            ),
            cancellable = true,
            require = 1,
            allow = 1
    )
    private void sableGuard$stopSplitAfterOwnerRemoval(final CallbackInfo ci) {
        if (this.subLevel.isRemoved()) {
            GuardDiagnostics.recordHeatmapSplitStop();
            GuardDiagnostics.warnLimited(
                    "removed-heatmap-split:" + this.subLevel.getUniqueId(),
                    "Stopped heatmap split after owner SubLevel {} became removed",
                    this.subLevel
            );
            ci.cancel();
        }
    }
}

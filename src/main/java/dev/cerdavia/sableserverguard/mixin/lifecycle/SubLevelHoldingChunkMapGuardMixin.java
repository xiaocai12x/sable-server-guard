package dev.cerdavia.sableserverguard.mixin.lifecycle;

import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.sublevel.storage.holding.SubLevelHoldingChunkMap;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SubLevelHoldingChunkMap.class, priority = 1050, remap = false)
public abstract class SubLevelHoldingChunkMapGuardMixin {
    @Shadow @Final private ServerSubLevelContainer container;

    @Inject(
            method = "saveAll()V",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/sublevel/storage/holding/SubLevelHoldingChunkMap;processChanges()V",
                    shift = At.Shift.AFTER
            ),
            require = 1
    )
    private void sableGuard$drainRemovalsBeforeSerialization(final CallbackInfo ci) {
        this.container.processSubLevelRemovals();
    }
}

package dev.cerdavia.sableserverguard.mixin.lifecycle;

import dev.cerdavia.sableserverguard.config.ConfigManager;
import dev.cerdavia.sableserverguard.lifecycle.HoldingThrashGuard;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.HoldingSubLevel;
import dev.ryanhcode.sable.sublevel.storage.holding.SubLevelHoldingChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SubLevelHoldingChunkMap.class, priority = 1050, remap = false)
public abstract class SubLevelHoldingChunkMapGuardMixin {
    @Shadow @Final private ServerLevel level;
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

    @Inject(method = "moveToUnloaded", at = @At("HEAD"), require = 1)
    private void sableGuard$trackRapidUnloadThrashing(
            final ServerSubLevel subLevel,
            final ChunkPos chunkPos,
            final CallbackInfo ci
    ) {
        if (subLevel != null && this.level != null && ConfigManager.get().isHoldingThrashBackoffActive()) {
            HoldingThrashGuard.recordUnload(subLevel.getUniqueId(), this.level.getGameTime());
        }
    }

    @Inject(
            method = "loadHoldingSubLevel",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/sublevel/ServerSubLevel;setLastSerializationPointer(Ldev/ryanhcode/sable/sublevel/storage/holding/GlobalSavedSubLevelPointer;)V"
            ),
            require = 1
    )
    private void sableGuard$recordHoldingLoadSuccess(final HoldingSubLevel holding, final CallbackInfo ci) {
        if (holding != null && holding.data() != null && this.level != null) {
            HoldingThrashGuard.recordLoadSuccess(holding.data().uuid(), this.level.getGameTime());
        }
    }

    @Inject(
            method = "loadHoldingSubLevel",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/slf4j/Logger;info(Ljava/lang/String;Ljava/lang/Object;Ljava/lang/Object;)V"
            ),
            require = 1
    )
    private void sableGuard$recordHoldingLoadFailure(final HoldingSubLevel holding, final CallbackInfo ci) {
        if (holding != null && holding.data() != null && this.level != null && ConfigManager.get().isHoldingThrashBackoffActive()) {
            HoldingThrashGuard.recordLoadFailure(holding.data().uuid(), this.level.getGameTime());
        }
    }
}

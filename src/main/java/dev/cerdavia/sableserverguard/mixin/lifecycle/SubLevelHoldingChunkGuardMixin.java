package dev.cerdavia.sableserverguard.mixin.lifecycle;

import dev.cerdavia.sableserverguard.config.ConfigManager;
import dev.cerdavia.sableserverguard.lifecycle.HoldingThrashGuard;
import dev.ryanhcode.sable.sublevel.storage.holding.SubLevelHoldingChunk;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelData;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SubLevelHoldingChunk.class, priority = 1050, remap = false)
public abstract class SubLevelHoldingChunkGuardMixin {
    @Inject(method = "canLoadSubLevel", at = @At("HEAD"), cancellable = true, require = 1)
    private static void sableGuard$deferThrashingHoldingSubLevel(
            final ServerLevel level,
            final SubLevelData data,
            final CallbackInfoReturnable<Boolean> cir
    ) {
        if (level == null || data == null || !ConfigManager.get().isHoldingThrashBackoffActive()) {
            return;
        }
        if (HoldingThrashGuard.isInCooldown(data.uuid(), level.getGameTime())) {
            cir.setReturnValue(false);
        }
    }
}

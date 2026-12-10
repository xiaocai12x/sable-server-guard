package dev.cerdavia.sableserverguard.mixin.lifecycle;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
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
}

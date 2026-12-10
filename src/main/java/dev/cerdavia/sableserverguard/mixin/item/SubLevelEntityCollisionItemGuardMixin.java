package dev.cerdavia.sableserverguard.mixin.item;

import dev.ryanhcode.sable.api.math.LevelReusedVectors;
import dev.ryanhcode.sable.sublevel.entity_collision.SubLevelEntityCollision;
import dev.cerdavia.sableserverguard.config.ConfigManager;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Optionally bypasses Sable's moving SubLevel voxel collision for {@link ItemEntity}.
 * Hot-toggleable via {@code itemIsolation.skipSubLevelBlockCollision} in {@code sable_server_guard.toml}.
 */
@Mixin(value = SubLevelEntityCollision.class, priority = 1050, remap = false)
public abstract class SubLevelEntityCollisionItemGuardMixin {
    @Inject(
            method = "collide(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Ldev/ryanhcode/sable/api/math/LevelReusedVectors;)Ldev/ryanhcode/sable/sublevel/entity_collision/SubLevelEntityCollision$CollisionInfo;",
            at = @At("HEAD"),
            cancellable = true,
            require = 1,
            remap = false
    )
    private static void sableGuard$skipItemSubLevelBlockCollision(
            final Entity entity,
            final Vec3 requestedMotion,
            final Vec3 inheritedMotion,
            final LevelReusedVectors sink,
            final CallbackInfoReturnable<SubLevelEntityCollision.CollisionInfo> cir
    ) {
        if (!(entity instanceof ItemEntity) || !ConfigManager.get().isSubLevelBlockCollisionSkipActive()) {
            return;
        }

        GuardDiagnostics.recordSubLevelBlockCollisionBypass();
        final SubLevelEntityCollision.CollisionInfo info = new SubLevelEntityCollision.CollisionInfo();
        info.motion = requestedMotion;
        cir.setReturnValue(info);
    }
}

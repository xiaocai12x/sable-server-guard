package dev.cerdavia.sableserverguard.mixin.item;

import dev.cerdavia.sableserverguard.config.ConfigManager;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import java.util.List;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.EntityGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Single non-destructive entry point that prevents {@link ItemEntity} movement and
 * {@code noCollision} checks from entering {@code SubLevelInclusiveLevelEntityGetter},
 * eliminating the O(N^2 * K) cross-SubLevel entity collision bottleneck while preserving
 * vanilla block collisions, world border checks, item merging, pickup, and hoppers.
 */
@Mixin(value = EntityGetter.class, priority = 1050)
public interface EntityGetterItemGuardMixin {
    @Inject(
            method = "getEntityCollisions(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;",
            at = @At("HEAD"),
            cancellable = true,
            require = 1
    )
    private void sableGuard$skipItemEntityCollisions(
            @Nullable final Entity entity,
            final AABB collisionBox,
            final CallbackInfoReturnable<List<VoxelShape>> cir
    ) {
        if (entity instanceof ItemEntity && ConfigManager.get().isEntityCollisionSkipActive()) {
            GuardDiagnostics.recordEntityCollisionBypass();
            cir.setReturnValue(List.of());
        }
    }
}

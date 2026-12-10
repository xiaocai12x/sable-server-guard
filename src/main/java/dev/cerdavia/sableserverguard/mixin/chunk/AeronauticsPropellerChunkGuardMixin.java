package dev.cerdavia.sableserverguard.mixin.chunk;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cerdavia.sableserverguard.chunk.NonLoadingChunkAccess;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Prevents Aeronautics' {@code PropellerBearingContraptionEntity.getBearingEntity()} from creating
 * {@code TicketType.UNKNOWN (lvl=33)} tickets via {@code Level.getBlockEntity(controllerPos)} on server levels.
 */
@Pseudo
@Mixin(
        targets = "dev.eriksonn.aeronautics.content.blocks.propeller.bearing.contraption.PropellerBearingContraptionEntity",
        priority = 1100,
        remap = false
)
public abstract class AeronauticsPropellerChunkGuardMixin {
    @WrapOperation(
            method = "getBearingEntity()Ldev/eriksonn/aeronautics/content/blocks/propeller/bearing/propeller_bearing/PropellerBearingBlockEntity;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"
            ),
            require = 1,
            remap = false
    )
    private BlockEntity sableGuard$readPropellerBearingWithoutTicket(
            final Level level,
            final BlockPos pos,
            final Operation<BlockEntity> original
    ) {
        if (level instanceof final ServerLevel serverLevel) {
            GuardDiagnostics.recordChunkReadGuardHit();
            return NonLoadingChunkAccess.getBlockEntityIfLoaded(serverLevel, pos);
        }
        return original.call(level, pos);
    }
}

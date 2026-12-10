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
 * Prevents Create's {@code ControlledContraptionEntity.getController()} from creating
 * {@code TicketType.UNKNOWN (lvl=33)} tickets via {@code Level.getBlockEntity(controllerPos)} on server levels.
 * <p>
 * When paired with Sable's {@code RapierPhysicsPipeline} (which calls {@code sable$getOrientation} every
 * physics step) and Aeronautics' {@code PropellerBearingContraptionEntity.getAngle(float)} (which overrides
 * {@code getAngle} to call {@code getController()}), {@code isLoaded + getBlockEntity} permanently traps every
 * visited Overworld propeller bearing chunk in a self-renewing {@code 23x23 = 529}-chunk leak until restart.
 */
@Pseudo
@Mixin(
        targets = "com.simibubi.create.content.contraptions.ControlledContraptionEntity",
        priority = 1100,
        remap = false
)
public abstract class CreateControlledContraptionChunkGuardMixin {
    @WrapOperation(
            method = "getController()Lcom/simibubi/create/content/contraptions/IControlContraption;",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"
            ),
            require = 1,
            remap = false
    )
    private BlockEntity sableGuard$readControllerWithoutTicket(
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

package dev.cerdavia.sableserverguard.mixin.chunk;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.cerdavia.sableserverguard.chunk.NonLoadingChunkAccess;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Prevents Simulated's {@code LodestoneTrackingMap.checkLoadedLodestonePositions} (executed every server tick)
 * from triggering {@code ServerChunkCache.getChunk(..., FULL, true)} via {@code ServerLevel.getBlockState}.
 * <p>
 * Because {@code ServerLevel.isLoaded(pos)} returns {@code true} for any chunk at ticket level {@code <= 33}
 * and {@code getBlockState(pos)} unconditionally adds a 1-tick {@code TicketType.UNKNOWN (lvl=33)} ticket on
 * cache miss, checking every tick creates a self-sustaining chunk-loading loop that permanently pins a
 * {@code 23x23 = 529}-chunk square around every visited Overworld lodestone until server restart.
 */
@Pseudo
@Mixin(
        targets = "dev.simulated_team.simulated.content.navigation_targets.lodestone_compass_compatability.LodestoneTrackingMap",
        priority = 1100,
        remap = false
)
public abstract class SimulatedLodestoneChunkGuardMixin {
    @WrapOperation(
            method = "checkLoadedLodestonePositions(Ldev/ryanhcode/sable/sublevel/tracking_points/SubLevelTrackingPointSavedData;Lnet/minecraft/server/level/ServerLevel;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"
            ),
            require = 1,
            remap = false
    )
    private BlockState sableGuard$readLodestoneStateWithoutTicket(
            final ServerLevel level,
            final BlockPos pos,
            final Operation<BlockState> original
    ) {
        GuardDiagnostics.recordChunkReadGuardHit();
        return NonLoadingChunkAccess.getBlockStateIfLoaded(level, pos, Blocks.LODESTONE.defaultBlockState());
    }
}

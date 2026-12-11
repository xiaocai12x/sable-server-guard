package dev.cerdavia.sableserverguard.mixin.lifecycle;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import dev.cerdavia.sableserverguard.access.PlotGuardAccess;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.level.chunk.LevelChunk$BoundTickingBlockEntity", priority = 1050)
public abstract class BoundTickingBlockEntityGuardMixin {
    @Shadow @Final private BlockEntity blockEntity;

    /**
     * 0 = unknown, 1 = permanently outside Sable's immutable plot bounds, 2 = inside plot bounds.
     * SubLevelContainer's origin/size fields are final and a BoundTickingBlockEntity's chunk never
     * changes, so normal world BEs skip getContainer() + inBounds() via a single L1 byte check.
     */
    @Unique
    private byte sableGuard$plotRegionState;

    @Inject(method = "tick()V", at = @At("HEAD"), cancellable = true, require = 1)
    private void sableGuard$stopTickerForDestroyedPlot(final CallbackInfo ci) {
        if (this.sableGuard$plotRegionState == 1) {
            return;
        }
        final BlockEntity be = this.blockEntity;
        if (be.isRemoved() || !be.hasLevel()) {
            return;
        }

        final SubLevelContainer container = SubLevelContainer.getContainer(be.getLevel());
        if (container == null) {
            return;
        }

        // Zero-allocation primitive chunk coordinate bounds check.
        final BlockPos pos = be.getBlockPos();
        final int chunkX = pos.getX() >> 4;
        final int chunkZ = pos.getZ() >> 4;
        if (this.sableGuard$plotRegionState == 0) {
            if (!container.inBounds(chunkX, chunkZ)) {
                this.sableGuard$plotRegionState = 1;
                return;
            }
            this.sableGuard$plotRegionState = 2;
        }

        final LevelPlot plot = container.getPlot(chunkX, chunkZ);
        if (plot == null || !((PlotGuardAccess) plot).sableGuard$hasChunkHolder(chunkX, chunkZ)) {
            GuardDiagnostics.recordStaleBlockEntityStop();
            GuardDiagnostics.warnLimited(
                    "stale-be:" + be.getType() + ':' + chunkX + ',' + chunkZ,
                    "Stopped stale block-entity ticker {} at {} after its Sable Plot was removed",
                    be.getType(), pos
            );
            be.setRemoved();
            ci.cancel();
        }
    }
}

package dev.cerdavia.sableserverguard.mixin.lifecycle;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.ryanhcode.sable.api.block.BlockEntitySubLevelActor;
import dev.ryanhcode.sable.api.block.BlockEntitySubLevelReactionWheel;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import dev.cerdavia.sableserverguard.access.PlotGuardAccess;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = LevelPlot.class, priority = 1050, remap = false)
public abstract class LevelPlotGuardMixin implements PlotGuardAccess {
    @Shadow @Final public ChunkPos plotPos;
    @Shadow @Final protected int logSize;
    @Shadow @Final private PlotChunkHolder[] chunks;
    @Shadow @Final private List<PlotChunkHolder> loadedChunks;
    @Shadow protected BoundingBox3i localBounds;
    @Shadow @Final protected Object2ObjectOpenHashMap<BlockPos, BlockEntitySubLevelActor> blockEntityActors;
    @Shadow @Final private Object2ObjectOpenHashMap<BlockPos, BlockEntitySubLevelReactionWheel> blockEntityReactionWheels;

    @Shadow protected abstract void onRemoveChunkHolder(LevelChunk levelChunk);

    @Override
    public boolean sableGuard$hasChunkHolder(final int globalChunkX, final int globalChunkZ) {
        final int lx = globalChunkX - (this.plotPos.x << this.logSize);
        final int lz = globalChunkZ - (this.plotPos.z << this.logSize);
        final int size = 1 << this.logSize;
        if (lx < 0 || lx >= size || lz < 0 || lz >= size) {
            return false;
        }
        return this.chunks[(lz << this.logSize) | lx] != null;
    }

    /**
     * Clears every Plot index before invoking chunk-unload callbacks while still delegating to
     * {@code original.call()} (with an empty {@code loadedChunks}) so other mods' HEAD/TAIL hooks
     * on {@code LevelPlot#onRemove} (such as SableBetterTPS's mutationVersion counter) execute normally.
     */
    @WrapMethod(method = "onRemove()V")
    private void sableGuard$safeOnRemove(final Operation<Void> original) {
        final List<PlotChunkHolder> toUnload = this.loadedChunks.isEmpty()
                ? List.of()
                : new ArrayList<>(this.loadedChunks);

        Arrays.fill(this.chunks, null);
        this.loadedChunks.clear();
        this.localBounds = null;
        this.blockEntityActors.clear();
        this.blockEntityReactionWheels.clear();

        // Run original with empty loadedChunks to preserve any sibling Mixin hooks (no @Overwrite).
        original.call();

        for (int i = 0; i < toUnload.size(); i++) {
            final PlotChunkHolder holder = toUnload.get(i);
            final LevelChunk levelChunk = holder.getChunk();
            if (levelChunk == null) {
                continue;
            }
            levelChunk.setLoaded(false);
            try {
                this.onRemoveChunkHolder(levelChunk);
            } catch (final Throwable t) {
                if (t instanceof VirtualMachineError || t instanceof LinkageError) {
                    throw (Error) t;
                }
                GuardDiagnostics.error(
                        "Plot chunk cleanup failed for {}; remaining chunks will still be released",
                        t,
                        levelChunk.getPos()
                );
            }
        }
    }
}

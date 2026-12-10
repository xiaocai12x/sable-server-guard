package dev.cerdavia.sableserverguard.chunk;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

/**
 * Read-only server chunk helpers that never invoke {@code ServerChunkCache.getChunkFutureMainThread}
 * and therefore never create {@code TicketType.UNKNOWN (lvl=33)} chunk tickets or block off-thread callers.
 * <p>
 * {@code ServerChunkCache.getChunkNow(cx, cz)} is also intercepted by Sable's {@code ServerChunkCacheMixin}
 * for SubLevel plot bounds, so both Overworld and SubLevel chunks are read transparently while loaded
 * without trapping departing chunks in a permanent level-33 self-refresh loop.
 */
public final class NonLoadingChunkAccess {
    private NonLoadingChunkAccess() {
    }

    public static BlockState getBlockStateIfLoaded(
            final ServerLevel level,
            final BlockPos pos,
            final BlockState unloadedFallback
    ) {
        if (level.isOutsideBuildHeight(pos)) {
            return Blocks.VOID_AIR.defaultBlockState();
        }
        final MinecraftServer server = level.getServer();
        if (server == null || !server.isSameThread()) {
            return unloadedFallback;
        }
        final LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) {
            return unloadedFallback;
        }
        return chunk.getBlockState(pos);
    }

    @Nullable
    public static BlockEntity getBlockEntityIfLoaded(final ServerLevel level, final BlockPos pos) {
        if (level.isOutsideBuildHeight(pos)) {
            return null;
        }
        final MinecraftServer server = level.getServer();
        if (server == null || !server.isSameThread()) {
            return null;
        }
        final LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) {
            return null;
        }
        return chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.IMMEDIATE);
    }
}

package dev.cerdavia.sableserverguard.entity;

import dev.cerdavia.sableserverguard.config.ConfigManager;
import dev.cerdavia.sableserverguard.config.SableGuardConfig;
import dev.cerdavia.sableserverguard.diagnostics.GuardDiagnostics;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * Enforces an optional, O(1) per-chunk ceiling on live {@link AreaEffectCloud} entities on server levels.
 * <p>
 * Disabled by default ({@code optionalGuards.areaEffectCloudChunkCapEnabled = false}). When enabled, this protects
 * against both live runaway cloud spawning and loading pre-existing corrupted chunks containing tens of thousands
 * of persisted {@code minecraft:area_effect_cloud} entities from disk: excess clouds are canceled in
 * {@code EntityJoinLevelEvent} before entering {@code EntitySectionStorage} or {@code EntityTickList}, and are
 * permanently purged on the next chunk save.
 */
public final class AreaEffectCloudGuard {
    public static final int DEFAULT_MAX_CLOUDS_PER_CHUNK = SableGuardConfig.DEFAULT_MAX_AREA_EFFECT_CLOUDS_PER_CHUNK;

    private static final Object LOCK = new Object();
    private static final Map<ServerLevel, LevelState> LEVELS = new IdentityHashMap<>();

    private AreaEffectCloudGuard() {
    }

    /**
     * Runs at {@code EventPriority.HIGHEST} to drop excess {@code AreaEffectCloud}s before other listeners
     * waste CPU on them (critical when disarming a chunk containing 90k+ saved clouds on load).
     */
    public static void onEntityJoinPreCheck(final EntityJoinLevelEvent event) {
        final SableGuardConfig cfg = ConfigManager.get();
        if (!cfg.areaEffectCloudChunkCapEnabled()) {
            return;
        }
        if (!(event.getLevel() instanceof final ServerLevel level)
                || !(event.getEntity() instanceof final AreaEffectCloud cloud)) {
            return;
        }
        final int cap = cfg.maxAreaEffectCloudsPerChunk();
        final BlockPos pos = cloud.blockPosition();
        final int cx = pos.getX() >> 4;
        final int cz = pos.getZ() >> 4;
        final long chunkKey = ChunkPos.asLong(cx, cz);
        final long gameTime = level.getGameTime();

        final int liveCount;
        synchronized (LOCK) {
            final LevelState state = LEVELS.get(level);
            if (state == null) {
                return;
            }
            final ChunkBucket bucket = state.byChunk.get(chunkKey);
            if (bucket == null || bucket.clouds.size() < cap) {
                return;
            }
            if (bucket.lastPrunedTick != gameTime) {
                pruneBucket(state, level, chunkKey, bucket, gameTime, true);
            }
            liveCount = bucket.clouds.size();
        }

        if (liveCount >= cap) {
            event.setCanceled(true);
            GuardDiagnostics.recordAreaEffectCloudCapDrop();
            GuardDiagnostics.warnLimited(
                    "aec_cap:" + level.dimension().location() + ":" + cx + "," + cz,
                    "Blocked excess AreaEffectCloud in {} chunk ({}, {}) (live={}, cap={}, loadedFromDisk={})",
                    level.dimension().location(),
                    cx,
                    cz,
                    liveCount,
                    cap,
                    event.loadedFromDisk()
            );
        }
    }

    /**
     * Runs at {@code EventPriority.LOWEST} (non-canceled events only) to commit surviving clouds
     * and enforce the cap if another listener reentrantly added clouds during {@code EntityJoinLevelEvent}.
     */
    public static void onEntityJoinCommit(final EntityJoinLevelEvent event) {
        final SableGuardConfig cfg = ConfigManager.get();
        if (!cfg.areaEffectCloudChunkCapEnabled()) {
            return;
        }
        if (event.isCanceled()
                || !(event.getLevel() instanceof final ServerLevel level)
                || !(event.getEntity() instanceof final AreaEffectCloud cloud)) {
            return;
        }
        final int cap = cfg.maxAreaEffectCloudsPerChunk();
        final BlockPos pos = cloud.blockPosition();
        final int cx = pos.getX() >> 4;
        final int cz = pos.getZ() >> 4;
        final long chunkKey = ChunkPos.asLong(cx, cz);
        final long gameTime = level.getGameTime();

        final int liveCount;
        final boolean accepted;
        synchronized (LOCK) {
            final LevelState state = LEVELS.computeIfAbsent(level, ignored -> new LevelState());
            final ChunkBucket bucket = state.byChunk.computeIfAbsent(chunkKey, ignored -> new ChunkBucket(cap));
            if (bucket.clouds.size() >= cap && bucket.lastPrunedTick != gameTime) {
                pruneBucket(state, level, chunkKey, bucket, gameTime, false);
            }
            if (bucket.clouds.size() >= cap) {
                liveCount = bucket.clouds.size();
                accepted = false;
            } else {
                if (!state.chunkByCloud.containsKey(cloud)) {
                    bucket.clouds.add(cloud);
                    state.chunkByCloud.put(cloud, chunkKey);
                }
                liveCount = bucket.clouds.size();
                accepted = true;
            }
        }

        if (!accepted) {
            event.setCanceled(true);
            GuardDiagnostics.recordAreaEffectCloudCapDrop();
            GuardDiagnostics.warnLimited(
                    "aec_cap:" + level.dimension().location() + ":" + cx + "," + cz,
                    "Blocked excess AreaEffectCloud in {} chunk ({}, {}) (live={}, cap={}, loadedFromDisk={})",
                    level.dimension().location(),
                    cx,
                    cz,
                    liveCount,
                    cap,
                    event.loadedFromDisk()
            );
        }
    }

    public static void onEntityLeave(final EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof final ServerLevel level)
                || !(event.getEntity() instanceof final AreaEffectCloud cloud)) {
            return;
        }
        synchronized (LOCK) {
            final LevelState state = LEVELS.get(level);
            if (state == null) {
                return;
            }
            final Long chunkKey = state.chunkByCloud.remove(cloud);
            if (chunkKey == null) {
                return;
            }
            final ChunkBucket bucket = state.byChunk.get(chunkKey.longValue());
            if (bucket != null) {
                bucket.clouds.remove(cloud);
                if (bucket.clouds.isEmpty()) {
                    state.byChunk.remove(chunkKey.longValue());
                }
            }
        }
    }

    public static void onLevelUnload(final LevelEvent.Unload event) {
        if (event.getLevel() instanceof final ServerLevel level) {
            synchronized (LOCK) {
                LEVELS.remove(level);
            }
        }
    }

    public static void clearAll() {
        synchronized (LOCK) {
            LEVELS.clear();
        }
    }

    public static int trackedCount(final ServerLevel level, final int chunkX, final int chunkZ) {
        final long chunkKey = ChunkPos.asLong(chunkX, chunkZ);
        final long gameTime = level.getGameTime();
        synchronized (LOCK) {
            final LevelState state = LEVELS.get(level);
            if (state == null) {
                return 0;
            }
            final ChunkBucket bucket = state.byChunk.get(chunkKey);
            if (bucket == null) {
                return 0;
            }
            pruneBucket(state, level, chunkKey, bucket, gameTime, true);
            return bucket.clouds.size();
        }
    }

    private static void pruneBucket(
            final LevelState state,
            final ServerLevel level,
            final long chunkKey,
            final ChunkBucket bucket,
            final long gameTime,
            final boolean removeIfEmpty
    ) {
        bucket.lastPrunedTick = gameTime;
        for (int i = bucket.clouds.size() - 1; i >= 0; i--) {
            final AreaEffectCloud existing = bucket.clouds.get(i);
            if (existing == null
                    || existing.isRemoved()
                    || existing.level() != level
                    || ChunkPos.asLong(existing.blockPosition()) != chunkKey) {
                bucket.clouds.remove(i);
                if (existing != null) {
                    state.chunkByCloud.remove(existing);
                }
            }
        }
        if (removeIfEmpty && bucket.clouds.isEmpty()) {
            state.byChunk.remove(chunkKey);
        }
    }

    private static final class LevelState {
        final Long2ObjectOpenHashMap<ChunkBucket> byChunk = new Long2ObjectOpenHashMap<>();
        final IdentityHashMap<AreaEffectCloud, Long> chunkByCloud = new IdentityHashMap<>();
    }

    private static final class ChunkBucket {
        final ArrayList<AreaEffectCloud> clouds;
        long lastPrunedTick = Long.MIN_VALUE;

        ChunkBucket(final int initialCap) {
            this.clouds = new ArrayList<>(Math.min(initialCap, 64));
        }
    }
}

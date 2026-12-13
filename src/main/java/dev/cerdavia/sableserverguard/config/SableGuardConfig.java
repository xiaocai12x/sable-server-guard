package dev.cerdavia.sableserverguard.config;

public record SableGuardConfig(
        boolean lifecycleEnabled,
        boolean yieldToSableBetterTps,
        boolean freezeVoidSubLevels,
        double voidFreezeDepthBelowMinY,
        boolean holdingThrashBackoffEnabled,
        boolean chunkLeakGuardEnabled,
        boolean itemIsolationEnabled,
        boolean skipEntityCollisions,
        boolean skipSubLevelBlockCollision,
        boolean collisionGuardEnabled,
        boolean guardNonFiniteMotion,
        double maxMotionSpeed,
        boolean pruneToPlotBounds,
        int maxLocalBlockScanVolume,
        boolean skipPrimedTntSubLevelCollision,
        boolean artOfForgingDragonMistGuard,
        boolean areaEffectCloudChunkCapEnabled,
        int maxAreaEffectCloudsPerChunk,
        int maxTrackedWarningKeys,
        int warnEveryNOccurrences,
        boolean trackBypassCounters
) {
    public static final double MIN_VOID_FREEZE_DEPTH = 0.0D;
    public static final double MAX_VOID_FREEZE_DEPTH = 4_096.0D;
    public static final double DEFAULT_VOID_FREEZE_DEPTH = 32.0D;

    public static final int MIN_WARNING_KEYS = 32;
    public static final int MAX_WARNING_KEYS = 16_384;
    public static final int MIN_WARN_CADENCE = 1;
    public static final int MAX_WARN_CADENCE = 100_000;

    public static final double MIN_MOTION_SPEED = 0.0D;
    public static final double MAX_MOTION_SPEED = 10_000.0D;
    public static final double DEFAULT_MAX_MOTION_SPEED = 128.0D;

    public static final int MIN_LOCAL_BLOCK_SCAN_VOLUME = 1_024;
    public static final int MAX_LOCAL_BLOCK_SCAN_VOLUME = 10_000_000;
    public static final int DEFAULT_MAX_LOCAL_BLOCK_SCAN_VOLUME = 65_536;

    public static final int MIN_AREA_EFFECT_CLOUDS_PER_CHUNK = 4;
    public static final int MAX_AREA_EFFECT_CLOUDS_PER_CHUNK = 1_024;
    public static final int DEFAULT_MAX_AREA_EFFECT_CLOUDS_PER_CHUNK = 32;

    public SableGuardConfig {
        if (!Double.isFinite(voidFreezeDepthBelowMinY)) {
            voidFreezeDepthBelowMinY = DEFAULT_VOID_FREEZE_DEPTH;
        } else {
            voidFreezeDepthBelowMinY = Math.clamp(voidFreezeDepthBelowMinY, MIN_VOID_FREEZE_DEPTH, MAX_VOID_FREEZE_DEPTH);
        }
        if (!Double.isFinite(maxMotionSpeed)) {
            maxMotionSpeed = DEFAULT_MAX_MOTION_SPEED;
        } else {
            maxMotionSpeed = Math.clamp(maxMotionSpeed, MIN_MOTION_SPEED, MAX_MOTION_SPEED);
        }
        maxLocalBlockScanVolume = Math.clamp(
                maxLocalBlockScanVolume,
                MIN_LOCAL_BLOCK_SCAN_VOLUME,
                MAX_LOCAL_BLOCK_SCAN_VOLUME
        );
        maxAreaEffectCloudsPerChunk = Math.clamp(
                maxAreaEffectCloudsPerChunk,
                MIN_AREA_EFFECT_CLOUDS_PER_CHUNK,
                MAX_AREA_EFFECT_CLOUDS_PER_CHUNK
        );
        maxTrackedWarningKeys = Math.clamp(maxTrackedWarningKeys, MIN_WARNING_KEYS, MAX_WARNING_KEYS);
        warnEveryNOccurrences = Math.clamp(warnEveryNOccurrences, MIN_WARN_CADENCE, MAX_WARN_CADENCE);
    }

    /** Backwards-compatible 18-arg constructor for existing tests/callers. */
    public SableGuardConfig(
            final boolean lifecycleEnabled,
            final boolean yieldToSableBetterTps,
            final boolean chunkLeakGuardEnabled,
            final boolean itemIsolationEnabled,
            final boolean skipEntityCollisions,
            final boolean skipSubLevelBlockCollision,
            final boolean collisionGuardEnabled,
            final boolean guardNonFiniteMotion,
            final double maxMotionSpeed,
            final boolean pruneToPlotBounds,
            final int maxLocalBlockScanVolume,
            final boolean skipPrimedTntSubLevelCollision,
            final boolean artOfForgingDragonMistGuard,
            final boolean areaEffectCloudChunkCapEnabled,
            final int maxAreaEffectCloudsPerChunk,
            final int maxTrackedWarningKeys,
            final int warnEveryNOccurrences,
            final boolean trackBypassCounters
    ) {
        this(
                lifecycleEnabled,
                yieldToSableBetterTps,
                true,
                DEFAULT_VOID_FREEZE_DEPTH,
                true,
                chunkLeakGuardEnabled,
                itemIsolationEnabled,
                skipEntityCollisions,
                skipSubLevelBlockCollision,
                collisionGuardEnabled,
                guardNonFiniteMotion,
                maxMotionSpeed,
                pruneToPlotBounds,
                maxLocalBlockScanVolume,
                skipPrimedTntSubLevelCollision,
                artOfForgingDragonMistGuard,
                areaEffectCloudChunkCapEnabled,
                maxAreaEffectCloudsPerChunk,
                maxTrackedWarningKeys,
                warnEveryNOccurrences,
                trackBypassCounters
        );
    }

    public static SableGuardConfig defaults() {
        return new SableGuardConfig(
                true,
                true,
                true,
                DEFAULT_VOID_FREEZE_DEPTH,
                true,
                true,
                true,
                true,
                true,
                true,
                true,
                DEFAULT_MAX_MOTION_SPEED,
                true,
                DEFAULT_MAX_LOCAL_BLOCK_SCAN_VOLUME,
                false,
                false,
                false,
                DEFAULT_MAX_AREA_EFFECT_CLOUDS_PER_CHUNK,
                512,
                100,
                false
        );
    }

    public boolean isVoidSubLevelFreezeActive() {
        return lifecycleEnabled && freezeVoidSubLevels;
    }

    public boolean isHoldingThrashBackoffActive() {
        return lifecycleEnabled && holdingThrashBackoffEnabled;
    }

    public boolean isEntityCollisionSkipActive() {
        return itemIsolationEnabled && skipEntityCollisions;
    }

    public boolean isSubLevelBlockCollisionSkipActive() {
        return itemIsolationEnabled && skipSubLevelBlockCollision;
    }

    public boolean isNonFiniteMotionGuardActive() {
        return collisionGuardEnabled && guardNonFiniteMotion;
    }

    public boolean isMotionSpeedLimitActive() {
        return collisionGuardEnabled && maxMotionSpeed > 0.0D;
    }

    public boolean isPlotBoundsPruningActive() {
        return collisionGuardEnabled && pruneToPlotBounds;
    }

    public boolean isPrimedTntCollisionSkipActive() {
        return collisionGuardEnabled && skipPrimedTntSubLevelCollision;
    }
}

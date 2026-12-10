package dev.cerdavia.sableserverguard.config;

public record SableGuardConfig(
        boolean lifecycleEnabled,
        boolean yieldToSableBetterTps,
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

    public static SableGuardConfig defaults() {
        return new SableGuardConfig(
                true,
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

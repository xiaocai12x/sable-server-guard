package dev.cerdavia.sableserverguard;

import dev.cerdavia.sableserverguard.config.SableGuardConfig;
import java.util.Set;

/**
 * Pure, Mixin-free decision policy for {@link SableGuardMixinPlugin}.
 */
public final class MixinPolicy {
    public static final String MIXIN_PACKAGE = "dev.cerdavia.sableserverguard.mixin.";
    public static final String LIFECYCLE_PREFIX = MIXIN_PACKAGE + "lifecycle.";
    public static final String CHUNK_PREFIX = MIXIN_PACKAGE + "chunk.";
    public static final String ITEM_PREFIX = MIXIN_PACKAGE + "item.";
    public static final String COLLISION_PREFIX = MIXIN_PACKAGE + "collision.";
    public static final String OPTIONAL_PREFIX = MIXIN_PACKAGE + "optional.";

    private static final Set<String> SABLE_BETTER_TPS_OVERLAPS = Set.of(
            LIFECYCLE_PREFIX + "SubLevelContainerGuardMixin",
            LIFECYCLE_PREFIX + "ServerSubLevelContainerGuardMixin",
            LIFECYCLE_PREFIX + "SubLevelHoldingChunkMapGuardMixin",
            COLLISION_PREFIX + "SubLevelCollisionPruneMixin"
    );

    private static final Set<String> SIMULATED_ONLY_MIXINS = Set.of(
            LIFECYCLE_PREFIX + "LaunchedPlungerEntityGuardMixin",
            CHUNK_PREFIX + "SimulatedLodestoneChunkGuardMixin"
    );

    private static final Set<String> CREATE_ONLY_MIXINS = Set.of(
            CHUNK_PREFIX + "CreateControlledContraptionChunkGuardMixin"
    );

    private static final Set<String> AERONAUTICS_ONLY_MIXINS = Set.of(
            CHUNK_PREFIX + "AeronauticsPropellerChunkGuardMixin"
    );

    private static final Set<String> ART_OF_FORGING_ONLY_MIXINS = Set.of(
            OPTIONAL_PREFIX + "DragonMistEffectGuardMixin"
    );

    private MixinPolicy() {
    }

    public static boolean shouldApply(
            final String mixinClassName,
            final SableGuardConfig config,
            final boolean sableBetterTpsPresent
    ) {
        return shouldApply(mixinClassName, config, sableBetterTpsPresent, true, true, true, true);
    }

    public static boolean shouldApply(
            final String mixinClassName,
            final SableGuardConfig config,
            final boolean sableBetterTpsPresent,
            final boolean simulatedPresent
    ) {
        return shouldApply(mixinClassName, config, sableBetterTpsPresent, simulatedPresent, true, true, true);
    }

    public static boolean shouldApply(
            final String mixinClassName,
            final SableGuardConfig config,
            final boolean sableBetterTpsPresent,
            final boolean simulatedPresent,
            final boolean createPresent,
            final boolean aeronauticsPresent
    ) {
        return shouldApply(
                mixinClassName,
                config,
                sableBetterTpsPresent,
                simulatedPresent,
                createPresent,
                aeronauticsPresent,
                true
        );
    }

    public static boolean shouldApply(
            final String mixinClassName,
            final SableGuardConfig config,
            final boolean sableBetterTpsPresent,
            final boolean simulatedPresent,
            final boolean createPresent,
            final boolean aeronauticsPresent,
            final boolean artOfForgingPresent
    ) {
        if (SIMULATED_ONLY_MIXINS.contains(mixinClassName) && !simulatedPresent) {
            return false;
        }
        if (CREATE_ONLY_MIXINS.contains(mixinClassName) && !createPresent) {
            return false;
        }
        if (AERONAUTICS_ONLY_MIXINS.contains(mixinClassName) && !aeronauticsPresent) {
            return false;
        }
        if (ART_OF_FORGING_ONLY_MIXINS.contains(mixinClassName)) {
            return artOfForgingPresent && config.artOfForgingDragonMistGuard();
        }
        if (mixinClassName.startsWith(LIFECYCLE_PREFIX)) {
            if (!config.lifecycleEnabled()) {
                return false;
            }
            if (sableBetterTpsPresent
                    && config.yieldToSableBetterTps()
                    && SABLE_BETTER_TPS_OVERLAPS.contains(mixinClassName)) {
                return false;
            }
            return true;
        }
        if (mixinClassName.startsWith(CHUNK_PREFIX)) {
            return config.chunkLeakGuardEnabled();
        }
        if (mixinClassName.startsWith(ITEM_PREFIX)) {
            return config.itemIsolationEnabled();
        }
        if (mixinClassName.startsWith(COLLISION_PREFIX)) {
            if (!config.collisionGuardEnabled()) {
                return false;
            }
            if (sableBetterTpsPresent
                    && config.yieldToSableBetterTps()
                    && SABLE_BETTER_TPS_OVERLAPS.contains(mixinClassName)) {
                return false;
            }
            return true;
        }
        return true;
    }

    public static String shortName(final String mixinClassName) {
        return mixinClassName.startsWith(MIXIN_PACKAGE)
                ? mixinClassName.substring(MIXIN_PACKAGE.length())
                : mixinClassName;
    }
}

package dev.cerdavia.sableserverguard;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.cerdavia.sableserverguard.config.SableGuardConfig;
import org.junit.jupiter.api.Test;

final class SableGuardMixinPluginTest {
    private static final String LEVEL_PLOT = MixinPolicy.LIFECYCLE_PREFIX + "LevelPlotGuardMixin";
    private static final String BOUND_BE = MixinPolicy.LIFECYCLE_PREFIX + "BoundTickingBlockEntityGuardMixin";
    private static final String SERVER_SUB = MixinPolicy.LIFECYCLE_PREFIX + "ServerSubLevelGuardMixin";
    private static final String HEATMAP = MixinPolicy.LIFECYCLE_PREFIX + "SubLevelHeatMapManagerGuardMixin";
    private static final String CONTAINER = MixinPolicy.LIFECYCLE_PREFIX + "SubLevelContainerGuardMixin";
    private static final String SERVER_CONTAINER = MixinPolicy.LIFECYCLE_PREFIX + "ServerSubLevelContainerGuardMixin";
    private static final String HOLDING_MAP = MixinPolicy.LIFECYCLE_PREFIX + "SubLevelHoldingChunkMapGuardMixin";
    private static final String RIGID_BODY = MixinPolicy.LIFECYCLE_PREFIX + "RigidBodyHandleGuardMixin";
    private static final String COMPANION = MixinPolicy.LIFECYCLE_PREFIX + "ActiveSableCompanionGuardMixin";
    private static final String PLUNGER = MixinPolicy.LIFECYCLE_PREFIX + "LaunchedPlungerEntityGuardMixin";
    private static final String LODESTONE_CHUNK = MixinPolicy.CHUNK_PREFIX + "SimulatedLodestoneChunkGuardMixin";
    private static final String CREATE_CONTRAPTION_CHUNK = MixinPolicy.CHUNK_PREFIX + "CreateControlledContraptionChunkGuardMixin";
    private static final String AERO_PROPELLER_CHUNK = MixinPolicy.CHUNK_PREFIX + "AeronauticsPropellerChunkGuardMixin";
    private static final String DRAGON_MIST = MixinPolicy.OPTIONAL_PREFIX + "DragonMistEffectGuardMixin";
    private static final String ITEM_GETTER = MixinPolicy.ITEM_PREFIX + "EntityGetterItemGuardMixin";
    private static final String ITEM_SUB_COLLISION = MixinPolicy.ITEM_PREFIX + "SubLevelEntityCollisionItemGuardMixin";
    private static final String COLLISION_ENTRY = MixinPolicy.COLLISION_PREFIX + "SubLevelCollisionEntryGuardMixin";
    private static final String COLLISION_PRUNE = MixinPolicy.COLLISION_PREFIX + "SubLevelCollisionPruneMixin";

    @Test
    void defaultsWithoutSableBetterTpsApplyCoreMixinsAndSkipOptionalGuards() {
        final SableGuardConfig cfg = SableGuardConfig.defaults();
        for (final String mixin : new String[]{
                LEVEL_PLOT, BOUND_BE, SERVER_SUB, HEATMAP,
                CONTAINER, SERVER_CONTAINER, HOLDING_MAP,
                RIGID_BODY, COMPANION, PLUNGER,
                LODESTONE_CHUNK, CREATE_CONTRAPTION_CHUNK, AERO_PROPELLER_CHUNK,
                ITEM_GETTER, ITEM_SUB_COLLISION,
                COLLISION_ENTRY, COLLISION_PRUNE
        }) {
            assertTrue(MixinPolicy.shouldApply(mixin, cfg, false, true, true, true, true), "Expected core mixin enabled: " + mixin);
        }

        // Optional non-Sable guard must be disabled by default even when target mod is installed
        assertFalse(MixinPolicy.shouldApply(DRAGON_MIST, cfg, false, true, true, true, true),
                "Art of Forging DragonMist guard must default to disabled");

        assertFalse(MixinPolicy.shouldApply(PLUNGER, cfg, false, false, true, true, true),
                "Simulated plunger mixin must skip cleanly when simulated is absent");
        assertFalse(MixinPolicy.shouldApply(LODESTONE_CHUNK, cfg, false, false, true, true, true),
                "Simulated lodestone chunk guard must skip cleanly when simulated is absent");
        assertFalse(MixinPolicy.shouldApply(CREATE_CONTRAPTION_CHUNK, cfg, false, true, false, true, true),
                "Create contraption chunk guard must skip cleanly when create is absent");
        assertFalse(MixinPolicy.shouldApply(AERO_PROPELLER_CHUNK, cfg, false, true, true, false, true),
                "Aeronautics propeller chunk guard must skip cleanly when aeronautics is absent");
        assertTrue(MixinPolicy.shouldApply(RIGID_BODY, cfg, false, false, false, false, false));
        assertTrue(MixinPolicy.shouldApply(COMPANION, cfg, false, false, false, false, false));
    }

    @Test
    void optionalDragonMistGuardRequiresBothOptInFlagAndModPresence() {
        final SableGuardConfig optIn = new SableGuardConfig(
                true, true, true,
                true, true, true,
                true, true, 128.0, true, 65_536, false,
                true, false, 32,
                512, 100, false
        );
        assertTrue(MixinPolicy.shouldApply(DRAGON_MIST, optIn, false, true, true, true, true));
        assertTrue(MixinPolicy.shouldApply(DRAGON_MIST, optIn, true, true, true, true, true));
        assertFalse(MixinPolicy.shouldApply(DRAGON_MIST, optIn, false, true, true, true, false),
                "Opted-in DragonMist guard must still skip cleanly when art_of_forging is absent");
    }

    @Test
    void yieldsOverlappingLifecycleAndCollisionPruneMixinsWhenSableBetterTpsPresent() {
        final SableGuardConfig cfg = SableGuardConfig.defaults();
        // Overlapping container/holding-map/collision-prune mixins yield cleanly to SableBetterTPS
        assertFalse(MixinPolicy.shouldApply(CONTAINER, cfg, true));
        assertFalse(MixinPolicy.shouldApply(SERVER_CONTAINER, cfg, true));
        assertFalse(MixinPolicy.shouldApply(HOLDING_MAP, cfg, true));
        assertFalse(MixinPolicy.shouldApply(COLLISION_PRUNE, cfg, true));

        // Non-overlapping lifecycle guards, chunk-leak guards, rigid-body/plunger guards, item isolation, and collision entry guard remain active
        assertTrue(MixinPolicy.shouldApply(LEVEL_PLOT, cfg, true));
        assertTrue(MixinPolicy.shouldApply(BOUND_BE, cfg, true));
        assertTrue(MixinPolicy.shouldApply(SERVER_SUB, cfg, true));
        assertTrue(MixinPolicy.shouldApply(HEATMAP, cfg, true));
        assertTrue(MixinPolicy.shouldApply(RIGID_BODY, cfg, true));
        assertTrue(MixinPolicy.shouldApply(COMPANION, cfg, true));
        assertTrue(MixinPolicy.shouldApply(PLUNGER, cfg, true, true));
        assertFalse(MixinPolicy.shouldApply(PLUNGER, cfg, true, false));
        assertTrue(MixinPolicy.shouldApply(LODESTONE_CHUNK, cfg, true, true, true, true));
        assertTrue(MixinPolicy.shouldApply(CREATE_CONTRAPTION_CHUNK, cfg, true, true, true, true));
        assertTrue(MixinPolicy.shouldApply(AERO_PROPELLER_CHUNK, cfg, true, true, true, true, true));
        assertFalse(MixinPolicy.shouldApply(DRAGON_MIST, cfg, true, true, true, true, true));
        assertTrue(MixinPolicy.shouldApply(ITEM_GETTER, cfg, true));
        assertTrue(MixinPolicy.shouldApply(ITEM_SUB_COLLISION, cfg, true));
        assertTrue(MixinPolicy.shouldApply(COLLISION_ENTRY, cfg, true));
    }

    @Test
    void respectsExplicitYieldDisabledFlag() {
        final SableGuardConfig cfg = new SableGuardConfig(
                true, false, true,
                true, true, true,
                true, true, 128.0, true, 65_536, false,
                false, false, 32,
                512, 100, false
        );
        assertTrue(MixinPolicy.shouldApply(CONTAINER, cfg, true));
        assertTrue(MixinPolicy.shouldApply(SERVER_CONTAINER, cfg, true));
        assertTrue(MixinPolicy.shouldApply(HOLDING_MAP, cfg, true));
        assertTrue(MixinPolicy.shouldApply(COLLISION_PRUNE, cfg, true));
    }

    @Test
    void disablesWholeFeatureGroupsWhenMasterFlagsOff() {
        final SableGuardConfig noLifecycle = new SableGuardConfig(
                false, true, true,
                true, true, true,
                true, true, 128.0, true, 65_536, false,
                false, false, 32,
                512, 100, false
        );
        assertFalse(MixinPolicy.shouldApply(BOUND_BE, noLifecycle, false));
        assertFalse(MixinPolicy.shouldApply(CONTAINER, noLifecycle, false));
        assertTrue(MixinPolicy.shouldApply(LODESTONE_CHUNK, noLifecycle, false));
        assertTrue(MixinPolicy.shouldApply(ITEM_GETTER, noLifecycle, false));
        assertTrue(MixinPolicy.shouldApply(COLLISION_PRUNE, noLifecycle, false));
        assertFalse(MixinPolicy.shouldApply(COLLISION_PRUNE, noLifecycle, true));
        assertTrue(MixinPolicy.shouldApply(COLLISION_ENTRY, noLifecycle, true));

        final SableGuardConfig noChunkLeak = new SableGuardConfig(
                true, true, false,
                true, true, true,
                true, true, 128.0, true, 65_536, false,
                false, false, 32,
                512, 100, false
        );
        assertFalse(MixinPolicy.shouldApply(LODESTONE_CHUNK, noChunkLeak, false));
        assertFalse(MixinPolicy.shouldApply(CREATE_CONTRAPTION_CHUNK, noChunkLeak, false));
        assertFalse(MixinPolicy.shouldApply(AERO_PROPELLER_CHUNK, noChunkLeak, false));
        assertTrue(MixinPolicy.shouldApply(BOUND_BE, noChunkLeak, false));

        final SableGuardConfig noItems = new SableGuardConfig(
                true, true, true,
                false, true, true,
                true, true, 128.0, true, 65_536, false,
                false, false, 32,
                512, 100, false
        );
        assertTrue(MixinPolicy.shouldApply(BOUND_BE, noItems, false));
        assertFalse(MixinPolicy.shouldApply(ITEM_GETTER, noItems, false));
        assertFalse(MixinPolicy.shouldApply(ITEM_SUB_COLLISION, noItems, false));
        assertTrue(MixinPolicy.shouldApply(COLLISION_ENTRY, noItems, false));

        final SableGuardConfig noCollision = new SableGuardConfig(
                true, true, true,
                true, true, true,
                false, true, 128.0, true, 65_536, false,
                false, false, 32,
                512, 100, false
        );
        assertFalse(MixinPolicy.shouldApply(COLLISION_ENTRY, noCollision, false));
        assertFalse(MixinPolicy.shouldApply(COLLISION_PRUNE, noCollision, false));
        assertTrue(MixinPolicy.shouldApply(ITEM_SUB_COLLISION, noCollision, false));
    }
}
